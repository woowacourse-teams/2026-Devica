#!/usr/bin/env python3
# Metric Collector 예약 작업의 스크립트. 함께 쓰는 명령(common.py 머리 주석)에 아래 전용 명령을 더한다.
# common.py, 그리고 "쓰인다"를 Recommendation Improver 와 같게 보려고 snapshot.py·survey.py 와 같은 디렉터리에 두고 실행한다.
from common import *  # noqa: F401,F403
from common import COMMANDS, json, sys
import survey as S

#   signals.py signals SESSIONS_FILE PROD_BASE_URL LOOKBACK_DAYS [EDITS_FILE]   신호를 같은 신호끼리 묶은 결과(제목·본문 포함)
#   signals.py issue   BODY_FILE                                    지표 피드백의 신호 키와 배포를 기다리는 걸린 규칙
#   signals.py survey  PAGEVIEWS_FILE SPEC                          설문 신호(제목·본문 포함)와 화면별 체류·이탈. SPEC 은 기준값 표가 든 명세 파일이나 git ref
#   signals.py survey-issue BODY_FILE                               설문 지표 피드백의 신호 키와 배포 대기 여부
# PAGEVIEWS_FILE 은 SESSIONS_FILE 과 같은 모양이고, 질문 화면(/questions/N)과 결과 화면의 $pageview 다.
# SESSIONS_FILE 은 prompt.md 의 HogQL 결과에서 세션마다 views 한 칸을 꺼내 모은 JSON 배열이다.
# view = [유닉스 초, 이벤트, 경로, purpose, category, "질문.선택지&질문.선택지…"]
# EDITS_FILE 은 추천 결과를 직접 고친 기록이다. 세션·사용 목적·OS 마다 마지막 기록 하나를 쿼리가 골라 둔 JSON 배열이다.
# edit = [유닉스 초, purpose, category, "질문.선택지&…", OS, CPU 추천, CPU 고친 값, 메모리 추천, 메모리 고친 값, 저장 공간 추천, 저장 공간 고친 값]
from collections import Counter
from datetime import timedelta
from statistics import median
import ast
import hashlib

MAIN = os.environ.get('MAIN_REF', 'origin/main')
DEVELOP = os.environ.get('DEVELOP_REF', 'origin/develop')
RESULT_EVENT = 'recommendation_result_viewed'
EDIT_SIGNAL = '추천 결과를 직접 고친 세션'
ITEM_LABEL = {'REQUIRED_CPU': 'CPU', 'MEMORY': '메모리', 'STORAGE': '저장 공간'}
CPU_TIERS = {'MAC': ('BASIC', 'PRO', 'MAX'), 'WINDOWS': ('U', 'P_HS', 'H', 'HX')}  # CPU_RANK 를 OS 별로 나눈 것
PLAN_LABEL = {'MAC': 'Mac', 'WINDOWS': 'Windows', 'BOTH': '둘 다'}
SUBJECT = {'REQUIRED_CPU': 'CPU 가', 'MEMORY': '메모리가', 'STORAGE': '저장 공간이'}


def problem(item, direction):
    return f"{SUBJECT[item]} {'과해요' if direction == 'DOWN' else '부족해요'}"


def parse_view(v):
    ts, event, path, purpose, category, pairs = v
    answers = {}
    for pair in urllib.parse.unquote(pairs or '').split('&'):
        if '.' in pair:
            q, o = pair.split('.', 1)
            answers.setdefault(q, []).append(o)
    return {'ts': int(float(ts)), 'event': event, 'path': (path or '').rstrip('/') or '/',
            'purpose': urllib.parse.unquote(purpose or '') or None,
            'category': urllib.parse.unquote(category or '') or None,
            'answers': {k: sorted(set(o)) for k, o in sorted(answers.items())}}


def load_sessions(path):
    data = json.loads(read(path))
    if isinstance(data, dict):
        data = data.get('results') or []
    if isinstance(data, str):
        # 커넥터가 돌려준 표 모양 그대로: 첫 줄은 열 이름, 그 뒤 한 줄에 한 행(파이썬 표기)
        data = [ast.literal_eval(l) for l in data.splitlines()[1:] if l.strip()]
    out = []
    for row in data:
        # 쿼리 결과 행([views])을 그대로 넣었어도 받는다
        if len(row) == 1 and isinstance(row[0], list) and row[0] and isinstance(row[0][0], list):
            row = row[0]
        out.append(sorted((parse_view(v) for v in row), key=lambda v: v['ts']))
    return out


def iso(ts):
    return datetime.fromtimestamp(ts, timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ')


def ts(iso_time):
    return int(datetime.fromisoformat(iso_time.replace('Z', '+00:00')).timestamp())


def changed_lines(first, last):
    lines = []
    for q in sorted(set(first) | set(last)):
        a, b = set(first.get(q, [])), set(last.get(q, []))
        if a != b:
            lines.append(f"{q}: {', '.join(sorted(a - b)) or '-'} → {', '.join(sorted(b - a)) or '-'}")
    return lines


def apply_lines(first, lines):
    out = {k: set(v) for k, v in first.items()}
    for line in lines:
        q, rest = line.split(':', 1)
        left, right = (s.strip() for s in rest.split('→', 1))
        q = q.strip()
        for o in ([] if left == '-' else [x.strip() for x in left.split(',')]):
            out.setdefault(q, set()).discard(o)
        for o in ([] if right == '-' else [x.strip() for x in right.split(',')]):
            out.setdefault(q, set()).add(o)
    return {k: sorted(v) for k, v in sorted(out.items()) if v}


def shape(v1, v2, plan):
    moved = {}
    for item in ITEMS:
        a, b = v1[plan][item]['rank'], v2[plan][item]['rank']
        if a != b:
            moved[item] = 'UP' if b > a else 'DOWN'
    if len(set(moved.values())) > 1:
        return 'conflict'
    return moved


def compare(v1, v2):
    # 처음·마지막 결과에서 (권장안, 항목, 방향) 신호를 만든다. 비교할 수 없으면 (None, 버린 이유)
    pref = lambda v: next((p for p in v if v[p]['preferred']), None)
    p1, p2 = pref(v1), pref(v2)
    if p1 != p2:
        return None, '권장안이 달라짐'
    if p1:
        s = shape(v1, v2, p1)
        if s == 'conflict':
            return None, '항목이 반대로 바뀜'
        if not s:
            return None, '바뀐 항목 없음'
        return [(p1, item, d) for item, d in s.items()], None
    shapes = {p: shape(v1, v2, p) for p in ('MAC', 'WINDOWS')}
    if 'conflict' in shapes.values():
        return None, '항목이 반대로 바뀜'
    dirs = {d for s in shapes.values() for d in s.values()}
    if not dirs:
        return None, '바뀐 항목 없음'
    if len(dirs) > 1:
        return None, '항목이 반대로 바뀜'
    out = []
    for item in ITEMS:
        on = [p for p in ('MAC', 'WINDOWS') if item in shapes[p]]
        if on:
            out.append(('BOTH' if len(on) == 2 else on[0], item, shapes[on[0]][item]))
    return out, None


def signal_key(purpose, plan_label, problem_text):
    # 두 신호 모두 사용 목적·권장안·항목·방향으로 묶는다. 답 조합과 바꾼 답은 주소별로 적는다. 앞의 표시로 두 신호의 키가 섞이지 않는다
    return json.dumps([purpose, plan_label, problem_text], ensure_ascii=False)


def edit_key(purpose, plan_label, problem_text):
    return json.dumps(['EDIT', purpose, plan_label, problem_text], ensure_ascii=False)


def parse_edit(row):
    ts, purpose, category, pairs, plan, *pairs_of_values = row
    view = parse_view([ts, 'recommended_spec_edited', '/result', purpose, category, pairs])
    # 고치지 않은 항목은 고친 값이 비어 있다
    view['plan'] = plan
    view['items'] = {item: (rec, ed) for item, rec, ed in zip(ITEMS, pairs_of_values[0::2], pairs_of_values[1::2])
                     if ed not in (None, '') and ed != rec}
    return view


def valid_value(plan, item, value):
    # 기록은 브라우저가 보낸 값이라 그대로 믿지 않는다. 한 건이 틀려도 그 기록만 버리고 실행은 이어 간다
    if item == 'REQUIRED_CPU':
        return value in CPU_TIERS.get(plan, ())
    return str(value).isdigit() and int(value) > 0


def display(item, value):
    if item == 'MEMORY':
        return f'{value}GB'
    if item == 'STORAGE':
        return f'{int(value) // 1024}TB' if int(value) >= 1024 else f'{value}GB'
    return value  # 등급 이름은 서버에 있다. 등급 코드로 적는다


def signals(path, prod, days, edits_path=None):
    now = datetime.now(timezone.utc)
    start = now - timedelta(days=int(days))
    start_iso, start_ts = start.strftime('%Y-%m-%dT%H:%M:%SZ'), int(start.timestamp())
    dropped, defs, rule_state, cache, groups = Counter(), {}, {}, {}, {}

    def prod_values(purpose, answers):
        # 200 이면 값, 400 이면 None(질문이 바뀌어 답이 맞지 않음), 그 밖의 오류면 'error'
        k = json.dumps([purpose, answers], sort_keys=True)
        if k not in cache:
            r = api(prod, purpose, answers)
            cache[k] = values(r['body']) if r['status'] == 200 else None if r['status'] == 400 else 'error'
        return cache[k]

    def rule_drop(purpose, seen, at):
        # 지금 운영 중인 규칙에 대한 반응이 아니면 버린 이유를, 맞으면 None 을 준다. seen 은 사용자가 본 답 조합들이다
        if purpose not in defs:
            dm, dd = definition(MAIN, purpose), definition(DEVELOP, purpose)
            defs[purpose] = dm
            rule_state[purpose] = (diff(dm, dd), history(MAIN, purpose, start_iso), interpretation_changed(dm, dd),
                                   interpretation_history(MAIN, purpose, start_iso), survey_changed(dm, dd),
                                   survey_history(MAIN, purpose, start_iso)) if dm else None
        dm = defs[purpose]
        if dm is None:
            return 'main 에 정의서가 없음(정의서 전체가 배포를 기다림)'
        pending, deployed, interpretation_pending, interpretation_deployed, survey_pending, survey_deployed = rule_state[purpose]
        # 점수 해석 규칙은 어느 답 조합에 걸리는지 답만으로 알 수 없어, 바뀌면 그 사용 목적의 세션을 모두 버린다
        if interpretation_pending:
            return '배포를 기다리는 점수 해석 규칙이 있음'
        if any(at < ts(t) for t in interpretation_deployed):
            return '배포 전에 본 점수 해석 규칙'
        # 선택지를 합치거나 지우면 같은 답이 배포 전후에 다른 사용자를 담는다
        if survey_pending:
            return '배포를 기다리는 설문 뜻 변경이 있음'
        if any(at < ts(t) for t in survey_deployed):
            return '설문 뜻이 바뀌기 전에 본 결과'
        hit_any = lambda ch: any(hit(dm, ch['before'], a) or hit(dm, ch['after'], a) for a in seen)
        if any(hit_any(ch) for ch in pending):
            return '배포를 기다리는 규칙에 걸림'
        if any(at < ts(c['time']) and any(hit_any(ch) for ch in c['changes']) for c in deployed):
            return '배포 전에 본 바뀐 규칙에 걸림'
        return None

    for views in load_sessions(path):
        if not views or views[0]['ts'] < start_ts:
            dropped['조회 기간 전에 시작한 세션'] += 1
            continue
        # 답이 없는 결과는 설문 전 기본 권장 사양이라, 답을 바꾼 것으로 보지 않는다
        results = [v for v in views if v['event'] == RESULT_EVENT and v['path'] == '/result' and v['answers']]
        if len({json.dumps([v['purpose'], v['answers']], sort_keys=True) for v in results}) < 2:
            dropped['다른 답 조합의 결과를 두 번 이상 보지 않음'] += 1
            continue
        first, last = results[0], results[-1]
        purpose = first['purpose']
        if not purpose or purpose != last['purpose']:
            dropped['처음과 마지막의 사용 목적이 다르거나 없음'] += 1
            continue
        if first['answers'] == last['answers']:
            dropped['처음과 마지막 답이 같음'] += 1
            continue
        reason = rule_drop(purpose, [v['answers'] for v in results], first['ts'])
        if reason:
            dropped[reason] += 1
            continue
        v1, v2 = prod_values(purpose, first['answers']), prod_values(purpose, last['answers'])
        if 'error' in (v1, v2):
            dropped['운영 서버 오류(일시적일 수 있음)'] += 1
            continue
        if v1 is None or v2 is None:
            dropped['운영 결과를 받지 못함(질문이 바뀜)'] += 1
            continue
        found, reason = compare(v1, v2)
        if found is None:
            dropped[reason] += 1
            continue
        lines = changed_lines(first['answers'], last['answers'])
        url = result_url(first['category'], purpose, first['answers'])
        for plan, item, direction in found:
            k = signal_key(purpose, PLAN_LABEL[plan], problem(item, direction))
            g = groups.setdefault(k, {'key': k, 'purpose': purpose, 'plan': PLAN_LABEL[plan], 'item': item,
                                      'direction': direction, 'problem': problem(item, direction),
                                      'count': 0, 'addresses': {}})
            g['count'] += 1
            # 주소 하나는 처음 답 조합과 바꾼 답의 짝이다. 같은 답 조합이라도 바꾼 답이 다르면 다른 주소다
            a = g['addresses'].setdefault((url, tuple(lines)), {'url': url, 'changed': lines, 'count': 0})
            a['count'] += 1

    # 직접 고친 신호는 사용자가 본 값과 원한 값이 기록에 있어 운영 결과를 다시 받지 않는다
    for e in (parse_edit(row) for row in (json.loads(read(edits_path)) if edits_path else [])):
        if e['ts'] < start_ts:
            dropped['직접 수정: 조회 기간 전에 고침'] += 1
            continue
        if not e['purpose'] or e['plan'] not in CPU_TIERS or not e['items']:
            dropped['직접 수정: 사용 목적·OS·고친 항목이 없음'] += 1
            continue
        if not all(valid_value(e['plan'], item, v) for item, pair in e['items'].items() for v in pair):
            dropped['직접 수정: 값이 올바르지 않음(OS 에 없는 CPU 등급, 숫자가 아닌 용량)'] += 1
            continue
        reason = rule_drop(e['purpose'], [e['answers']], e['ts'])
        if reason:
            dropped[f'직접 수정: {reason}'] += 1
            continue
        for item, (rec, ed) in e['items'].items():
            rank = lambda v: CPU_RANK.get(v, -1) if item == 'REQUIRED_CPU' else int(v)
            direction = 'DOWN' if rank(ed) < rank(rec) else 'UP'
            k = edit_key(e['purpose'], PLAN_LABEL[e['plan']], problem(item, direction))
            g = groups.setdefault(k, {'key': k, 'kind': 'EDIT', 'purpose': e['purpose'], 'plan': PLAN_LABEL[e['plan']],
                                      'item': item, 'direction': direction, 'problem': problem(item, direction),
                                      'count': 0, 'addresses': {}})
            g['count'] += 1
            url = result_url(e['category'], e['purpose'], e['answers'])
            a = g['addresses'].setdefault(url, {'url': url, 'edits': Counter(), 'count': 0})
            a['count'] += 1
            a['edits'][(rec, ed)] += 1

    period = f"{start_iso[:10]} ~ {now.strftime('%Y-%m-%d')}"
    out = []
    for g in sorted(groups.values(), key=lambda g: (-g['count'], g['key'])):
        # 주소는 건수가 많은 것부터. 주소별 줄은 "주소 N:" 으로 결과 화면 주소 칸의 N 번째 줄을 가리킨다
        addresses = sorted(g.pop('addresses').values(), key=lambda a: (-a['count'], a['url'], a.get('changed', [])))
        g['urls'] = [a['url'] for a in addresses]
        g['counts'] = [a['count'] for a in addresses]
        head = ['### 결과 화면 주소', '', *g['urls'], '',
                '### 어느 권장안인가요?', '', g['plan'], '',
                '### 어떤 점이 맞지 않았나요?', '', g['problem'], '',
                '### 더 알려 주실 내용', '', '_No response_', '']
        basis = [f'- 기간: {period}', f"- 건수: {g['count']}", f"- 주소별 건수: {', '.join(map(str, g['counts']))}"]
        if g.get('kind') == 'EDIT':
            item = g['item']
            g['edits'] = [{'address': n, 'recommended': rec, 'edited': ed, 'count': c}
                          for n, a in enumerate(addresses, 1)
                          for (rec, ed), c in sorted(a['edits'].items(), key=lambda x: (-x[1], x[0]))]
            g['title'] = f"[제품 추천 지표] {g['plan']} 권장안에서 {g['problem']} (직접 수정)"
            g['body'] = '\n'.join([
                *head, '### 고친 값', '',
                *[f"주소 {x['address']}: {ITEM_LABEL[item]}: {display(item, x['recommended'])} → {display(item, x['edited'])} ({x['count']}건)"
                  for x in g['edits']], '',
                '### 근거 지표', '', basis[0], f'- 신호: {EDIT_SIGNAL}', *basis[1:],
                f"- 사용자가 제품 추천 결과의 {ITEM_LABEL[item]} 값을 직접 {'낮춰' if g['direction'] == 'DOWN' else '높여'} 제품을 검색했다.",
                ''])
            out.append(g)
            continue
        g['changed'] = [{'address': n, 'lines': a['changed']} for n, a in enumerate(addresses, 1)]
        plan_title = 'Mac·Windows' if g['plan'] == '둘 다' else g['plan']
        moved = '내려간' if g['direction'] == 'DOWN' else '올라간'
        g['title'] = f"[제품 추천 지표] {plan_title} 권장안에서 {g['problem']}"
        g['body'] = '\n'.join([
            *head, '### 바꾼 답', '',
            *[f"주소 {x['address']}: {line}" for x in g['changed'] for line in x['lines']], '',
            '### 근거 지표', '', basis[0], '- 신호: 답을 바꿔 다시 본 세션', *basis[1:],
            f"- \"{g['problem']}\"는 사용자가 고른 것이 아니라, 답을 바꾼 뒤 {SUBJECT[g['item']]} {moved} 것을 보고 추정한 것이다.",
            ''])
        out.append(g)
    # 서버 오류로 세지 못한 세션이 있으면 건수가 실제보다 적을 수 있다. 이번 실행은 피드백을 닫지 않는다
    incomplete = dropped['운영 서버 오류(일시적일 수 있음)'] > 0
    return {'period': period, 'start': start_iso, 'groups': out, 'dropped': dict(dropped), 'incomplete': incomplete}


def issue(body_path):
    text = read(body_path)
    f, m = fields(text), metric(text)
    if not m['urls']:
        return {'key': None, 'error': '결과 화면 주소가 없다'}
    purpose = m['urls'][0]['purpose']
    plan, problem_text = f.get('어느 권장안인가요?', ''), f.get('어떤 점이 맞지 않았나요?', '')
    edited = bool(f.get('고친 값'))
    key = (edit_key if edited else signal_key)(purpose, plan, problem_text)
    out = {'key': key, 'purpose': purpose, 'pending': []}
    dm, dd = definition(MAIN, purpose), definition(DEVELOP, purpose)
    if dm is None:
        out['pending'].append('main 에 정의서가 없음')
        return out
    changed = {c['address']: c['lines'] for c in m['changed']}
    combos = []
    for u in m['urls']:
        a = u['answers']
        # 직접 고친 신호는 답을 바꾸지 않았다. 본 답 조합은 주소의 것 하나다. 답을 바꾼 신호는 주소마다 자기 바꾼 답을 적용한다
        combos += [a] if edited else [a, apply_lines(a, changed.get(u['address'], []))]
    hit_any = lambda ch: any(hit(dm, ch['before'], a) or hit(dm, ch['after'], a) for a in combos)
    out['pending'] = [ch['key'] for ch in diff(dm, dd) if hit_any(ch)]
    if interpretation_changed(dm, dd):
        out['pending'].append('interpretation')
    if survey_changed(dm, dd):
        out['pending'].append('survey')
    return out


def stale(body_path, new_path):
    # 조회 기간만 바뀐 것은 근거가 바뀐 것이 아니다. 주소·건수·바꾼 답·고친 값이 바뀌었는지만 본다
    lines = lambda p: [l.rstrip() for l in read(p).replace('\r', '').strip().splitlines() if not l.startswith('- 기간:')]
    return {'stale': lines(body_path) != lines(new_path)}


# ---- 설문 신호 ----

SURVEY_PREFIX = '[제품 추천 설문 지표]'
DWELL, EXIT, UNUSED = '체류가 긴 화면', '이탈이 많은 화면', '쓰이지 않는 질문'
SURVEY_TITLE = {DWELL: '화면에서 오래 머물러요', EXIT: '화면에서 이탈이 많아요', UNUSED: '질문이 어디에도 쓰이지 않아요'}
SPEC_PATH = 'recommendation-improvement/interface/components/metric-collector.md'
DEPLOY_MARGIN = 30 * 60  # main 커밋 뒤 운영 배포가 끝나기까지. 이 사이에 시작한 세션은 어느 정의서를 봤는지 모른다
QUESTION_PATH = re.compile(r'/questions/(\d+)')


def survey_changed(d1, d2):
    # 설문의 뜻이 바뀌었는지(d1 → d2). 질문·선택지를 더하기만 했거나 문구만 바꾼 것은 아니다
    if not d1 or not d2:
        return False
    q1, q2 = S.questions_of(d1), S.questions_of(d2)
    shape = lambda q: ((q.get('input') or 'SINGLE'), q.get('exclusive'), q.get('showWhen'))
    options = lambda q: {o['code'] for o in q.get('options') or []}
    return any(c not in q2 or not options(q) <= options(q2[c]) or shape(q) != shape(q2[c])
               for c, q in q1.items())


def survey_history(ref, purpose, since=None):
    return [time for _, time, _, before, after in definition_commits(ref, purpose, since)
            if survey_changed(before, after)]


def main_commits(purpose):
    # main 에서 정의서가 바뀐 커밋 [(유닉스 초, sha, 제목)], 오래된 것부터
    lines = git('log', '--first-parent', '--format=%H%x1f%cI%x1f%s', MAIN, '--', *paths(DEF_PATH.format(purpose))).stdout.splitlines()
    return [(ts(utc(t)), sha, subject) for sha, t, subject in (l.split('\x1f', 2) for l in reversed(lines))]


def survey_version(ref, purpose):
    # 설문 API 의 version 과 같다: 정의서 파일 바이트의 SHA-256 앞 12자
    if os.path.isfile(ref):
        with open(ref, 'rb') as f:
            raw = f.read()
    else:
        raw = show(ref, DEF_PATH.format(purpose), text=False).stdout
    return hashlib.sha256(raw).hexdigest()[:12]


def thresholds(spec):
    # 명세의 기준값 표. 하나라도 읽을 수 없으면 None
    text = read(spec) if os.path.isfile(spec) else git('show', f'{spec}:{SPEC_PATH}').stdout
    cell = lambda name: (re.search(rf'^\| {re.escape(name)} \|[^|\n]*\|([^|\n]*)\|', text, re.M) or [None, ''])[1].strip()

    def nums(name, pattern):
        m = re.fullmatch(pattern, cell(name))
        return [float(x) for x in m.groups()] if m else None

    def days(name):
        m = re.fullmatch(r'(?:최근 )?(\d+)(주|일)', cell(name))
        return int(m[1]) * (7 if m[2] == '주' else 1) if m else None

    t = {'days': days('설문 조회 기간'), 'sample': nums('화면 최소 표본', r'(\d+)세션'),
         'dwell': nums('긴 체류', r'([\d.]+)배, (\d+)초'), 'exit': nums('많은 이탈', r'([\d.]+)배, ([\d.]+)%, (\d+)세션'),
         'unused_days': days('쓰이지 않은 기간')}
    return t if all(t.values()) else None


def screens(d, answers=None):
    # resolveScreens 와 같다. 답이 없으면(중간에 그만둔 세션) 노출 조건과 상관없이 정해지는 앞쪽 화면까지만
    out = []
    for step in d['survey']['steps']:
        qs = step['questions']
        if answers is None:
            if all(q.get('showWhen') for q in qs):
                break
        elif not any(q.get('showWhen') is None or ev(q['showWhen'], answers) for q in qs):
            continue
        out.append(step)
    return out


def step_of(d, code):
    # 첫 질문 코드가 code 인 단계. 화면 하나를 이 코드로 가리킨다
    return next((s for s in (d or {'survey': {'steps': []}})['survey']['steps'] if s['questions'][0]['code'] == code), None)


def survey_runs(views, start_ts):
    # (사용 목적, 결과 화면 앞의 질문 화면 이동 [(시각, 번호)], 결과 화면 또는 None). 잇단 같은 번호는 하나로 본다
    by = {}
    for v in views:
        if v['purpose']:
            by.setdefault(v['purpose'], []).append(v)
    for purpose, vs in by.items():
        first = next((i for i, v in enumerate(vs) if QUESTION_PATH.fullmatch(v['path'])), None)
        if first is None or vs[first]['ts'] < start_ts:
            continue
        run, result = [], None
        for v in vs[first:]:
            if v['path'] == '/result':
                result = v
                break
            m = QUESTION_PATH.fullmatch(v['path'])
            if m and not (run and run[-1][1] == int(m[1])):
                run.append((v['ts'], int(m[1])))
        yield purpose, run, result


def survey(path, spec):
    t = thresholds(spec)
    if t is None:
        return {'thresholds': None, 'groups': [], 'screens': [], 'dropped': {}}
    now = datetime.now(timezone.utc)
    start = now - timedelta(days=t['days'])
    period = f"{start.strftime('%Y-%m-%d')} ~ {now.strftime('%Y-%m-%d')}"
    dropped, commits, defs, stats = Counter(), {}, {}, {}

    def at(ref, purpose):
        if (ref, purpose) not in defs:
            defs[ref, purpose] = definition(ref, purpose)
        return defs[ref, purpose]

    runs = (r for views in load_sessions(path) for r in survey_runs(views, int(start.timestamp())))
    for key, (purpose, run, result) in enumerate(runs):
        if purpose not in commits:
            commits[purpose] = main_commits(purpose)
        t0, t1 = run[0][0], (result or {'ts': run[-1][0]})['ts']
        seen = [c for c in commits[purpose] if c[0] <= t0]
        if not seen:
            dropped['main 에 정의서가 없던 때'] += 1
            continue
        if t0 - seen[-1][0] < DEPLOY_MARGIN or any(t0 < c[0] <= t1 for c in commits[purpose]):
            dropped['배포 중이거나 도중에 배포된 세션'] += 1
            continue
        d, now_main = at(seen[-1][1], purpose), at(MAIN, purpose)
        if d is None or now_main is None:
            dropped['main 에 정의서가 없던 때'] += 1
            continue
        listed = screens(d, result['answers'] if result else None)
        if result and any(not 1 <= n <= len(listed) for _, n in run):
            dropped['화면 번호가 화면 수를 넘음'] += 1
            continue
        for i, (when, n) in enumerate(run):
            if not 1 <= n <= len(listed):
                continue
            step = listed[n - 1]
            code = step['questions'][0]['code']
            if step.get('layout') == 'CURRENT_SPEC':
                continue
            # 세션이 본 화면이 지금 main 의 것과 다르면 바뀐 설문의 효과와 섞인다
            if step != step_of(now_main, code):
                dropped['지금 main 과 다른 화면(세션·화면)'] += 1
                continue
            s = stats.setdefault((purpose, code), {'entered': set(), 'exits': 0, 'dwell': {}})
            s['entered'].add(key)
            following = run[i + 1][1] if i + 1 < len(run) else None
            if key not in s['dwell'] and (following == n + 1 or following is None and result):
                s['dwell'][key] = (run[i + 1][0] if following else result['ts']) - when
            if following is None and not result:
                s['exits'] += 1

    groups, rows = [], []
    for purpose in sorted({p for p, _ in stats} | set(main_purposes())):
        dm, dd = at(MAIN, purpose), at(DEVELOP, purpose)
        if dm is None:
            continue
        listed = dm['survey']['steps']
        fixed = {s['questions'][0]['code'] for s in screens(dm)}
        here = []
        for n, step in enumerate(listed, 1):
            code = step['questions'][0]['code']
            s = stats.get((purpose, code))
            if not s:
                continue
            dwell = sorted(s['dwell'].values())
            here.append({'purpose': purpose, 'screen': n, 'code': code, 'questions': len(step['questions']),
                         'sessions': len(s['entered']), 'dwell_median': median(dwell) if dwell else None,
                         # 중간에 그만둔 세션은 앞쪽 화면에서만 어디서 그만뒀는지 안다. 그 뒤 화면은 이탈률을 내지 않는다
                         'exits': s['exits'] if code in fixed and n > 1 else None,
                         'pending': step != step_of(dd, code)})
        rows += here
        big = [r for r in here if r['sessions'] >= t['sample'][0]]
        rates = [r['exits'] / r['sessions'] for r in big if r['exits'] is not None]
        exit_median = median(rates) if rates else None
        for r in big:
            others = [o['dwell_median'] for o in big if o['questions'] == 1 and o is not r and o['dwell_median'] is not None]
            base = median(others) if others else None
            dwell = r['dwell_median'] / r['questions'] if r['dwell_median'] is not None else None
            if base is not None and dwell is not None and dwell >= t['dwell'][0] * base and dwell >= t['dwell'][1]:
                per = f", 질문 {r['questions']}개라 질문당 {dwell:g}초" if r['questions'] > 1 else ''
                groups.append(survey_group(dm, purpose, r['code'], DWELL, r['pending'], period, [
                    f"- 이 화면: 체류 중앙값 {r['dwell_median']:g}초 ({r['sessions']}세션{per})",
                    f'- 비교: 같은 사용 목적의 다른 단일 질문 화면 체류 중앙값들의 중앙값 {base:g}초']))
            if r['exits'] is not None and exit_median is not None:
                rate = r['exits'] / r['sessions']
                if rate >= t['exit'][0] * exit_median and rate * 100 >= t['exit'][1] and r['exits'] >= t['exit'][2]:
                    groups.append(survey_group(dm, purpose, r['code'], EXIT, r['pending'], period, [
                        f"- 이 화면: 이탈 {rate * 100:.0f}% ({r['exits']} / {r['sessions']}세션)",
                        f'- 비교: 같은 사용 목적 화면의 이탈률 중앙값 {exit_median * 100:.0f}%']))
        groups += unused(purpose, dm, dd, commits.get(purpose) or main_commits(purpose), now, t['unused_days'], at)
    return {'thresholds': t, 'period': period, 'groups': groups, 'screens': rows, 'dropped': dict(dropped)}


def main_purposes():
    for d in paths(os.path.dirname(DEF_PATH)):
        r = git('ls-tree', '--name-only', f'{MAIN}:{d}')
        if r.returncode == 0:
            break
    out = r.stdout.split()
    return [f[:-4] for f in out if f.endswith('.yml') and not f.endswith('.retired.yml')]


def unused(purpose, dm, dd, history, now, min_days, at):
    out = []
    for code, q in S.questions_of(dm).items():
        if S.used(dm, code):
            continue
        # 지금까지 이어서 쓰이지 않은 커밋들 중 가장 오래된 것이 그렇게 된 커밋이다
        since = None
        for c in reversed(history):
            d = at(c[1], purpose)
            if d is None or code not in S.questions_of(d) or S.used(d, code):
                break
            since = c
        if since is None or now.timestamp() - since[0] < min_days * 86400:
            continue
        pending = dd is None or S.questions_of(dd).get(code) != q or S.used(dd, code)
        out.append(survey_group(dm, purpose, code, UNUSED, pending, None, [
            f'- 쓰이지 않게 된 커밋: {since[1][:7]} {since[2]} ({iso(since[0])[:10]})',
            f'- 지난 기간: {int((now.timestamp() - since[0]) // 86400)}일']))
    return out


def survey_key(purpose, signal, code):
    return json.dumps(['SURVEY', purpose, signal, code], ensure_ascii=False)


def survey_group(dm, purpose, code, signal, pending, period, basis):
    step = step_of(dm, code) or next(s for s in dm['survey']['steps'] if any(q['code'] == code for q in s['questions']))
    codes = [code] if signal == UNUSED else [q['code'] for q in step['questions']]
    title = S.questions_of(dm)[code]['title'] if signal == UNUSED else step.get('title') or step['questions'][0]['title']
    body = '\n'.join([
        '### 사용 목적', '', purpose, '', '### 질문', '', ', '.join(codes), '', '### 질문 제목', '', title, '',
        '### 이 화면에서 고른 답', '', '_No response_', '', '### 지금까지 고른 답', '', '_No response_', '',
        '### 설문 버전', '', survey_version(MAIN, purpose), '', '### 어떤 점이 맞지 않았나요?', '', '기타', '',
        '### 더 알려 주실 내용', '', '_No response_', '', '### 근거 지표', '',
        *([f'- 기간: {period}'] if period else []), f'- 신호: {signal}', *basis, ''])
    return {'key': survey_key(purpose, signal, code), 'purpose': purpose, 'signal': signal, 'questions': codes,
            'pending': pending, 'title': f'{SURVEY_PREFIX} {purpose} "{title}" {SURVEY_TITLE[signal]}', 'body': body}


def survey_issue(body_path):
    text = read(body_path)
    f = fields(text)
    purpose, code = f.get('사용 목적', ''), f.get('질문', '').split(',')[0].strip()
    signal = (re.search(r'^- 신호: (.+)$', f.get('근거 지표', ''), re.M) or [None, ''])[1].strip()
    dm, dd = definition(MAIN, purpose), definition(DEVELOP, purpose)
    if signal == UNUSED:
        q = S.questions_of(dm).get(code) if dm else None
        pending = q is None or dd is None or S.questions_of(dd).get(code) != q or S.used(dd, code)
    else:
        pending = dm is None or step_of(dm, code) != step_of(dd, code)
    return {'key': survey_key(purpose, signal, code), 'pending': bool(pending)}


COMMANDS.update({
    'signals': lambda r: signals(*r),
    'issue': lambda r: issue(*r),
    'stale': lambda r: stale(*r),
    'survey': lambda r: survey(*r),
    'survey-issue': lambda r: survey_issue(*r),
})

if __name__ == '__main__':
    cmd, *rest = sys.argv[1:]
    if cmd not in COMMANDS:
        sys.exit(f'알 수 없는 명령: {cmd}')
    print(json.dumps(COMMANDS[cmd](rest), ensure_ascii=False, indent=1))
