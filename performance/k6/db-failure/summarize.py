"""k6 CSV 출력을 묶음(시나리오 이름의 접두어: nodb, db, cache)별, 시간 구간별로 집계한다.

사용: python3 summarize.py <k6.csv> [--outage 'YYYY-MM-DD HH:MM:SS' 'YYYY-MM-DD HH:MM:SS'] [--bucket 10]
--outage 는 장애 시작(재부팅 명령)과 DB 복구 시각(KST, 날짜 포함). 주면 장애 전·중·후로 나눠 집계한다.
"""
import argparse
import csv
from collections import Counter, defaultdict
from datetime import datetime, timedelta, timezone

KST = timezone(timedelta(hours=9))


def outcome(row):
    if row['status'] == '0':
        # k6 오류 코드 1050 이 요청 제한 시간 초과다
        return 'timeout' if row['error_code'] == '1050' else f"conn-error({row['error_code']})"
    return row['status']


def load(path):
    rows = []
    with open(path, newline='') as f:
        for row in csv.DictReader(f):
            if row['metric_name'] != 'http_req_duration' or not row['scenario'] or row['scenario'] == 'default':
                continue
            group = row['scenario'].split('_', 1)[0]
            sent_ms = dict(tag.split('=', 1) for tag in row['extra_tags'].split('&') if '=' in tag)['sent_ms']
            rows.append({'group': group, 'api': row['scenario'],
                         'sent': datetime.fromtimestamp(int(sent_ms) / 1000, KST),
                         'ms': float(row['metric_value']), 'outcome': outcome(row)})
    return sorted(rows, key=lambda r: r['sent'])


def pct(values, p):
    values = sorted(values)
    return values[min(len(values) - 1, int(len(values) * p))] if values else 0


def stats(rows):
    outcomes = Counter(r['outcome'] for r in rows)
    errors = [r for r in rows if r['outcome'] != '200']
    ms = [r['ms'] for r in rows]
    return {
        'n': len(rows),
        'err%': round(100 * len(errors) / len(rows), 1) if rows else 0,
        'status': dict(outcomes),
        'p50': round(pct(ms, 0.5)),
        'p95': round(pct(ms, 0.95)),
        'max': round(max(ms, default=0)),
        'first_err': errors[0]['sent'].strftime('%H:%M:%S') if errors else '-',
        'last_err': errors[-1]['sent'].strftime('%H:%M:%S') if errors else '-',
    }


def table(title, groups):
    print(f'\n## {title}\n')
    print('| 묶음 | 요청 | 오류율 | 상태 | p50 ms | p95 ms | max ms | 첫 오류 | 마지막 오류 |')
    print('|---|---|---|---|---|---|---|---|---|')
    for name, rows in groups.items():
        s = stats(rows)
        print(f"| {name} | {s['n']} | {s['err%']}% | {s['status']} | {s['p50']} | {s['p95']} | {s['max']} "
              f"| {s['first_err']} | {s['last_err']} |")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('csv')
    parser.add_argument('--outage', nargs=2, metavar=('START', 'END'))
    parser.add_argument('--bucket', type=int, default=10, help='시간대별 표의 구간 길이(초)')
    args = parser.parse_args()

    rows = load(args.csv)
    if not rows:
        raise SystemExit('집계할 요청이 없습니다.')

    by_group = defaultdict(list)
    by_api = defaultdict(list)
    for r in rows:
        by_group[r['group']].append(r)
        by_api[r['api']].append(r)
    table('전체 (묶음별)', dict(sorted(by_group.items())))
    table('전체 (API별)', dict(sorted(by_api.items())))

    if args.outage:
        start, end = (datetime.fromisoformat(t).replace(tzinfo=KST) for t in args.outage)
        if end <= start:
            raise SystemExit('--outage 의 복구 시각이 시작 시각보다 늦어야 합니다.')
        for label, keep in [('장애 전', lambda t: t < start), ('장애 중', lambda t: start <= t < end),
                            ('장애 후', lambda t: t >= end)]:
            table(label, {g: [r for r in rs if keep(r['sent'])] for g, rs in sorted(by_group.items())})

    print(f'\n## 시간대별 ({args.bucket}초, 보낸 시각 기준)\n')
    print('| 시각 | 묶음 | 요청 | 오류 | 상태 | p95 ms | max ms |')
    print('|---|---|---|---|---|---|---|')
    buckets = defaultdict(list)
    for r in rows:
        epoch = int(r['sent'].timestamp())
        t = datetime.fromtimestamp(epoch - epoch % args.bucket, KST)
        buckets[(t, r['group'])].append(r)
    for (t, group), rs in sorted(buckets.items()):
        s = stats(rs)
        errors = s['n'] - s['status'].get('200', 0)
        print(f"| {t:%m-%d %H:%M:%S} | {group} | {s['n']} | {errors} | {s['status']} | {s['p95']} | {s['max']} |")


if __name__ == '__main__':
    main()
