import { useCallback, useEffect, useLayoutEffect, useMemo, useState } from 'react';
import { Redirect, Route, Switch } from 'wouter';
import { useHistoryState, usePathname, useSearch } from 'wouter/use-browser-location';
import { track } from './analytics';
import { BoardPage } from './BoardPage';
import { BoardPostPage } from './BoardPostView';
import { FaqView } from './FaqView';
import { forget, useFetched } from './fetched';
import { IntroView } from './IntroView';
import { LandingPage } from './LandingPage';
import { ProductDetailView } from './ProductDetailView';
import { type ProductListState, ProductListView } from './ProductListView';
import {
  editedSpec,
  editProperties,
  fetchCpuTiers,
  type SearchCondition,
  type SortType,
  type SpecEdits,
  specCondition,
  validTier,
} from './products';
import { QuestionView } from './QuestionView';
import {
  type Answers,
  fetchSurvey,
  isScreenAnswered,
  pruneHiddenAnswers,
  resolveScreens,
  toSearchParams,
} from './questions';
import { type ResultOs, ResultView } from './ResultView';
import { fetchRecommendation, OutdatedAnswersError, osValueOf, preferredOsOf, type Spec } from './recommendation';
import {
  answerEntries,
  answersOf,
  backLabelOf,
  boardEntryUrl,
  conditionOf,
  currentNavState,
  DESKTOP_MEDIA,
  editEntries,
  editsOf,
  flowEntries,
  flowOf,
  go,
  goBack,
  isBoardScreen,
  listEntries,
  type NavState,
  PATHS,
  positiveOf,
  query,
  replace,
  screenOf,
  sortOf,
  specOsOf,
  titleOf,
} from './routes';
import { SelectionView } from './SelectionView';
import { SiteFooter } from './SiteFooter';
import { SiteHeader } from './SiteHeader';
import { SiteNotice } from './SiteNotice';

// 화면은 두 흐름으로 나뉜다.
// - 추천 흐름: 첫 화면(서비스 소개) → 제품 선택 → 사용 목적 → 기본 권장 사양 → 질문 → 결과 → 맞춤 목록
// - 검색 흐름(UC-07): 제품 유형 선택 → 전체 목록 → 제품 상세
// 공통 FAQ와 질문 게시판은 어느 화면에서든 헤더로 연다.
// 화면 안의 뒤로 버튼은 브라우저 뒤로 가기와 같은 곳으로 간다. 앱 밖에서 바로 들어왔으면 정해 둔 화면으로 간다.
export function App() {
  const pathname = usePathname();
  const search = useSearch();

  // 없는 주소 화면이 제목을 바꿀 수 있게 먼저 정한다. 부모의 useEffect 는 자식보다 늦게 돌아 자식이 바꾼 제목을 덮는다.
  useLayoutEffect(() => {
    document.title = titleOf(pathname);
  }, [pathname]);

  // 제품 유형 선택과 제품 목록은 주소가 같고 category 쿼리로만 나뉜다. 둘 사이를 오가는 것도 화면이 바뀐 것으로 본다.
  const choosingCategory = pathname === PATHS.products && new URLSearchParams(search).get('category') === null;

  // 새 화면은 맨 위에서, 뒤로 가기로 돌아온 화면은 보던 위치에서 연다. 목록은 제품을 그린 뒤 한 번 더 맞춘다.
  // biome-ignore lint/correctness/useExhaustiveDependencies: 화면이 바뀔 때마다 돌아야 한다. 같은 화면에서 조건만 바꿀 때는 스크롤을 건드리지 않는다.
  useEffect(() => {
    window.scrollTo(0, currentNavState().scrollY ?? 0);
  }, [pathname, choosingCategory]);

  const params = new URLSearchParams(search);
  const screen = screenOf(pathname);

  const boardHref = boardEntryUrl(pathname, params);
  const inBoard = isBoardScreen(screen);

  // 판정을 바꾸면 index.html 의 테마 스크립트도 함께 바꾼다.
  useLayoutEffect(() => {
    document.documentElement.dataset.theme = inBoard || screen === 'faq' ? 'light' : 'dark';
  }, [inBoard, screen]);

  // 게시판 진입점은 헤더의 "질문 게시판" 링크다. 데스크톱은 게시판 밖의 화면이 바뀔 때마다 그 링크가 보인 것으로 센다.
  // 모바일은 링크가 메뉴 안에 있어 메뉴를 열 때 센다(SiteHeader).
  // biome-ignore lint/correctness/useExhaustiveDependencies: 같은 화면에서 조건만 바꿀 때는 다시 세지 않는다.
  useEffect(() => {
    if (!inBoard && window.matchMedia(DESKTOP_MEDIA).matches) {
      track('board_entry_viewed', {});
    }
  }, [pathname]);

  // 게시판 밖에서 게시판으로 들어올 때만 센다. 게시판 안에서 목록·글·작성을 오가는 것은 세지 않는다.
  useEffect(() => {
    if (inBoard) {
      track('board_entered', {});
    }
  }, [inBoard]);

  // 가이드는 선택한 제품·목적과 관계없이 공통 FAQ를 연다.
  const openFaq = () => {
    if (screen !== 'faq' || search !== '') {
      go(PATHS.faq);
    }
  };

  // 헤더의 "제품 목록". 상세에서 누르면 들어오기 전 목록으로 돌아간다.
  // 추천 흐름에서 이미 유형을 골랐다면 유형 선택을 건너뛰고 그 목록을 연다. 첫 화면은 유형을 고르는 중이라 예외다.
  const openSearch = () => {
    if (screen === 'products') {
      return;
    }
    if (screen === 'detail' && currentNavState().from === 'products') {
      window.history.back();
      return;
    }
    const category = screen === 'category' ? null : params.get('category');
    go(`${PATHS.products}${query([['category', category]])}`);
  };

  return (
    <>
      <SiteNotice />
      <SiteHeader
        onGuide={openFaq}
        onProductList={openSearch}
        boardHref={boardHref}
        onBoard={() => go(boardHref)}
        boardActive={inBoard}
        productListActive={screen === 'products' || screen === 'matched' || screen === 'detail'}
        guideActive={screen === 'faq'}
      />
      <main className={screen === 'home' ? 'probe probe--home' : 'probe'} id="main-content" tabIndex={-1}>
        <Switch>
          <Route path={PATHS.home}>
            <LegacyRedirect params={params} />
          </Route>
          <Route path={PATHS.category}>
            <CategoryPage />
          </Route>
          <Route path={PATHS.purpose}>
            <PurposePage params={params} />
          </Route>
          <Route path={PATHS.intro}>
            <IntroPage params={params} search={search} />
          </Route>
          <Route path={PATHS.question}>{({ step }) => <QuestionPage params={params} step={step} />}</Route>
          <Route path={PATHS.result}>
            <ResultPage params={params} />
          </Route>
          <Route path={PATHS.matched}>
            <MatchedListPage params={params} search={search} />
          </Route>
          <Route path={PATHS.products}>
            <AllListPage params={params} search={search} />
          </Route>
          <Route path={PATHS.detail}>{({ id }) => <DetailPage id={positiveOf(id)} />}</Route>
          <Route path={PATHS.faq}>
            <FaqPage />
          </Route>
          <Route path={PATHS.boardWrite}>
            <BoardPage params={params} writing />
          </Route>
          <Route path={PATHS.boardPost}>{({ id }) => <BoardPostPage id={id} />}</Route>
          <Route path={PATHS.board}>
            <BoardPage params={params} />
          </Route>
          <Route>
            <NotFound />
          </Route>
        </Switch>
      </main>
      <SiteFooter />
    </>
  );
}

type PageProps = {
  params: URLSearchParams;
};

// 주소를 두기 전에는 헤더 링크가 /?view=products, /?view=faq 였다. 이미 퍼진 링크가 계속 열리게 새 주소로 옮긴다.
function LegacyRedirect({ params }: PageProps) {
  const view = params.get('view');
  if (view === 'products') {
    return <Redirect to={PATHS.products} replace />;
  }
  if (view === 'faq') {
    return <Redirect to={PATHS.faq} replace />;
  }
  return <LandingPage />;
}

function CategoryPage() {
  const navState = useHistoryState<NavState | null>();
  return (
    <SelectionView
      categoryCode={null}
      back={{ label: backLabelOf(navState?.from ?? 'home'), onClick: () => goBack(PATHS.home) }}
      onSelect={(code) => go(`${PATHS.purpose}${query([['category', code]])}`)}
    />
  );
}

function PurposePage({ params }: PageProps) {
  const { category } = flowOf(params);
  if (category === null) {
    return <NotFound />;
  }
  return (
    <SelectionView
      categoryCode={category}
      back={{ label: '← 제품 다시 고르기', onClick: () => goBack(PATHS.category, 'category') }}
      onSelect={(code) => go(`${PATHS.intro}${query(flowEntries({ category, purpose: code }))}`)}
    />
  );
}

const surveyKeyOf = (purpose: string) => `survey:${purpose}`;

// 설문은 사용 목적마다 다르다. 기본 권장 사양 화면과 질문 화면이 같은 응답을 쓴다.
function useSurvey(purpose: string | null) {
  return useFetched(purpose === null ? null : surveyKeyOf(purpose), () => fetchSurvey(purpose ?? ''));
}

// 질문 중의 답은 주소에 담지 않는다. 문항마다 주소에 복사해 두면 앞으로 가기로 바꾸기 전 답이 되살아난다.
// 탭 저장소에 한 벌만 두어 새로고침에서만 복원하고, 공유 링크로는 넘기지 않는다.
const ANSWERS_KEY = 'devica.answers';

function loadAnswers(purpose: string): Answers {
  try {
    const saved: unknown = JSON.parse(sessionStorage.getItem(ANSWERS_KEY) ?? 'null');
    if (typeof saved === 'object' && saved !== null && 'answers' in saved && 'purpose' in saved) {
      return saved.purpose === purpose ? (saved.answers as Answers) : {};
    }
  } catch {
    // 저장소를 쓸 수 없으면(사생활 보호 모드 등) 답 없이 시작한다.
  }
  return {};
}

function saveAnswers(purpose: string, answers: Answers): void {
  try {
    sessionStorage.setItem(ANSWERS_KEY, JSON.stringify({ purpose, answers }));
  } catch {
    // 저장하지 못해도 진행에는 지장이 없다. 새로고침하면 답이 사라질 뿐이다.
  }
}

function IntroPage({ params, search }: PageProps & { search: string }) {
  const { category, purpose } = flowOf(params);
  const survey = useSurvey(purpose);
  if (category === null || purpose === null) {
    return <NotFound />;
  }
  const screens = resolveScreens(survey.data ?? { steps: [], version: null }, {});
  return (
    <IntroView
      categoryCode={category}
      purposeCode={purpose}
      onBack={() => goBack(`${PATHS.purpose}${query([['category', category]])}`, 'purpose')}
      onStart={() => {
        track('onboarding_started', { category, purpose });
        saveAnswers(purpose, {});
        go(`/questions/1${search}`);
      }}
      canStart={screens.length > 0}
      questionsFailed={survey.failed}
      questionsLoading={survey.data === null && !survey.failed}
      // 답을 비워 보내면 조정 전 기본 권장 사양이 온다. 답하지 않았으니 제품 추천 결과를 거치지 않고 맞춤 목록을 바로 연다.
      onBaseline={() => {
        saveAnswers(purpose, {});
        go(`${PATHS.matched}${search}`, { searching: true });
      }}
    />
  );
}

function QuestionPage({ params, step }: PageProps & { step: string }) {
  const flow = flowOf(params);
  const { purpose } = flow;
  const { data, failed } = useSurvey(purpose);
  const navState = useHistoryState<NavState | null>();
  const [answers, setAnswers] = useState<Answers>(() => (purpose === null ? {} : loadAnswers(purpose)));
  const number = positiveOf(step);
  const suffix = query(flowEntries(flow));

  if (flow.category === null || purpose === null || number === null) {
    return <NotFound />;
  }
  if (failed) {
    return (
      <section className="view-panel">
        <p className="notice" role="alert">
          질문을 불러오지 못했습니다. 잠시 뒤에 새로고침해 주세요.
        </p>
      </section>
    );
  }
  if (data === null) {
    return (
      <section className="view-panel">
        <p className="section-description">질문을 불러오는 중입니다…</p>
      </section>
    );
  }

  const current = pruneHiddenAnswers(data, answers);
  const screens = resolveScreens(data, current);
  const outdated = screens.findIndex((screen) =>
    screen.questions.some(({ question }) =>
      (answers[question.code] ?? []).some((code) => !(current[question.code] ?? []).includes(code)),
    ),
  );
  const revisit = screens.findIndex(
    (screen, index) => index === outdated || (!screen.currentSpec && !isScreenAnswered(screen, current)),
  );
  // 돌아간 화면의 직전 방문 기록이 이전 문항이라는 보장이 없다. 화면의 "이전"은 문항 순서를 따른다.
  if (revisit >= 0 && revisit < number - 1) {
    return (
      <Redirect
        to={`/questions/${revisit + 1}${suffix}`}
        replace
        state={{ ...navState, from: undefined, reviewQuestion: Object.keys(answers).length > 0 }}
      />
    );
  }

  // 답이 바뀌어 문항이 줄었거나 없는 번호로 들어왔으면 남은 마지막 문항으로 보낸다.
  if (number > screens.length && screens.length > 0) {
    return <Redirect to={`/questions/${screens.length}${suffix}`} replace state={{ ...navState, from: undefined }} />;
  }

  const answer = (code: string, values: string[]) => {
    // 답이 바뀌면 딸린 질문이 사라질 수 있다. 사라진 질문의 답은 함께 지운다.
    const next = pruneHiddenAnswers(data, { ...current, [code]: values });
    setAnswers(next);
    saveAnswers(purpose, next);
    if (navState?.reviewQuestion === true) {
      const answeredScreen = resolveScreens(data, next)[number - 1];
      if (answeredScreen !== undefined && isScreenAnswered(answeredScreen, next)) {
        window.history.replaceState({ ...navState, reviewQuestion: undefined }, '');
      }
    }
  };

  const settle = () => {
    setAnswers(current);
    saveAnswers(purpose, current);
  };

  const goPrevious = () => {
    settle();
    if (number === 1) {
      goBack(`${PATHS.intro}${suffix}`, 'intro');
      return;
    }
    goBack(`/questions/${number - 1}${suffix}`, 'question');
  };

  const goNext = () => {
    settle();
    if (number < screens.length) {
      go(`/questions/${number + 1}${suffix}`);
      return;
    }
    track('onboarding_completed', flow);
    go(`${PATHS.result}${query([...flowEntries(flow), ...answerEntries(current)])}`);
  };

  return (
    <QuestionView
      purpose={purpose}
      surveyVersion={data.version}
      screens={screens}
      stepCount={data.steps.length}
      index={number - 1}
      answers={current}
      outdated={outdated === number - 1 || (navState?.reviewQuestion === true && revisit === number - 1)}
      onAnswer={answer}
      onPrevious={goPrevious}
      onNext={goNext}
    />
  );
}

// 결과와 맞춤 목록은 주소의 사용 목적과 답으로 권장 사양을 받는다. 새로고침과 공유 링크도 같은 길을 탄다.
// 유형이 없으면 권장 사양을 받아도 제품을 찾을 수 없다. 두 화면이 같은 조건으로 주소를 거른다.
function useRecommendation(params: URLSearchParams) {
  const { category, purpose } = flowOf(params);
  const answers = toSearchParams(answersOf(params));
  return useFetched(category === null || purpose === null ? null : `recommendation:${purpose}?${answers}`, () =>
    fetchRecommendation(purpose ?? '', answers),
  );
}

// 주소에 OS 가 없으면 선호한 OS 를 보여준다. 선호가 없으면 두 권장안을 함께 보여준다.
function resultOsOf(params: URLSearchParams, specs: Spec[]): ResultOs {
  return specOsOf(params) ?? (preferredOsOf(specs) as ResultOs | null) ?? 'BOTH';
}

// 맞춤 목록은 OS 하나씩 본다. 결과 화면에서 고른 OS 로 열고, "둘 다"였으면 선호한 OS, 선호도 없으면 첫 권장안으로 연다.
function matchedOsOf(params: URLSearchParams, specs: Spec[]): string | null {
  const chosen = specOsOf(params);
  if (chosen !== null && chosen !== 'BOTH') {
    return chosen;
  }
  return preferredOsOf(specs) ?? (specs.length === 0 ? null : osValueOf(specs[0]));
}

// 주소에 OS 가 없으면 기본 OS 로 채운다. 다른 OS 의 등급이 남아 있으면 목록이 버린다.
function withOs(condition: SearchCondition, defaultOs: string | null): SearchCondition {
  return condition.os === null ? { ...condition, os: defaultOs } : condition;
}

type RecommendationStatusProps = {
  failed: boolean;
  error: unknown;
  onRetry: () => void;
  // 답을 다시 받으러 보낼 설문 시작 화면이다.
  restartTo: string;
  // 다시 시작할 때 낡은 설문을 버릴 사용 목적이다.
  purpose: string;
};

function RecommendationStatus({ failed, error, onRetry, restartTo, purpose }: RecommendationStatusProps) {
  // 다시 시도해도 같은 답이라 또 거부된다. 설문을 처음부터 다시 하게 한다. 받아 둔 설문이 낡았으니 최신으로 다시 받는다.
  if (error instanceof OutdatedAnswersError) {
    return (
      <section className="view-panel" aria-live="polite">
        <p className="notice" role="alert">
          질문이 바뀌어 다시 답해야 해요.
        </p>
        <button
          className="button button--primary button--wide"
          type="button"
          onClick={() => {
            forget(surveyKeyOf(purpose));
            go(restartTo);
          }}
        >
          설문 다시 시작
        </button>
      </section>
    );
  }
  return (
    <section className="view-panel" aria-live="polite">
      {failed ? (
        <>
          <p className="notice" role="alert">
            제품 추천 결과를 불러오지 못했습니다. 잠시 뒤에 다시 시도해 주세요.
          </p>
          <button className="button button--primary button--wide" type="button" onClick={onRetry}>
            다시 시도
          </button>
        </>
      ) : (
        <p className="section-description">제품 추천 결과를 불러오는 중입니다…</p>
      )}
    </section>
  );
}

function ResultPage({ params }: PageProps) {
  const recommendation = useRecommendation(params);
  // 맞춤 목록과 같은 key 라 한 번만 받는다. CPU 를 고칠 때 선택지로 쓴다.
  const tiers = useFetched('cpu-tiers', fetchCpuTiers);
  const specs = recommendation.data?.specs ?? null;
  const { category, purpose } = flowOf(params);
  const loaded = specs !== null;

  // 질문을 거쳤든 건너뛰었든, 다시 들어왔든 권장 사양이 보이면 보낸다. OS 를 바꿔도 권장 사양은 다시 받지 않아 또 보내지 않는다.
  useEffect(() => {
    if (loaded) {
      track('recommendation_result_viewed', { category, purpose });
    }
  }, [loaded, category, purpose]);

  if (category === null || purpose === null) {
    return <NotFound />;
  }
  const restartTo = `${PATHS.intro}${query(flowEntries(flowOf(params)))}`;
  if (specs === null) {
    return (
      <RecommendationStatus
        failed={recommendation.failed}
        error={recommendation.error}
        onRetry={recommendation.retry}
        restartTo={restartTo}
        purpose={purpose}
      />
    );
  }
  const reanswer = () => {
    forget(surveyKeyOf(purpose));
    go(restartTo);
  };
  const os = resultOsOf(params, specs);
  const edits = editsOf(params);
  const withOs = (next: ResultOs) => {
    const copy = new URLSearchParams(params);
    copy.set('specOs', next);
    return copy.toString();
  };
  // 고친 사양은 방문 기록을 쌓지 않고 주소에만 남긴다. 새로고침해도, 맞춤 목록에 다녀와도 그대로다.
  const withEdits = (next: SpecEdits) => {
    const copy = new URLSearchParams(params);
    copy.delete('edit');
    for (const [key, value] of editEntries(next)) {
      copy.append(key, value);
    }
    replace(`${PATHS.result}?${copy}`);
  };
  const onEdit = (specOs: string, code: string, value: string | null) => {
    const { [code]: _, ...rest } = edits[specOs] ?? {};
    withEdits({ ...edits, [specOs]: value === null ? rest : { ...rest, [code]: value } });
  };
  const onSearch = () => {
    // 보이는 권장안 중 고친 것만 센다. 제품 추천 개선 루프가 이 기록으로 맞지 않은 항목과 원한 값을 안다.
    for (const spec of specs) {
      const properties = editProperties(spec, editedSpec(spec, edits, tiers.data));
      if (properties !== null && (os === 'BOTH' || os === properties.os)) {
        track('recommended_spec_edited', { category, purpose, ...properties });
      }
    }
    // 고친 값은 검색 조건으로 바꿔 넘기고 edit 도 함께 넘긴다. 맞춤 목록이 OS 탭을 바꿀 때 그 OS 의 고친 사양으로 다시 채운다.
    const next = new URLSearchParams(withOs(os));
    const edited = specs.map((spec) => editedSpec(spec, edits, tiers.data));
    go(`${PATHS.matched}?${withSpecCondition(next, edited)}`, { searching: true });
  };
  return (
    <ResultView
      categoryCode={category}
      purposeCode={purpose}
      specs={specs}
      os={os}
      edits={edits}
      tiers={tiers.data}
      tiersFailed={tiers.failed}
      onRetryTiers={tiers.retry}
      onChangeOs={(next) => replace(`${PATHS.result}?${withOs(next)}`)}
      onEdit={onEdit}
      onResetEdits={(specOs) => {
        const { [specOs]: _, ...rest } = edits;
        withEdits(rest);
      }}
      onSearch={onSearch}
      onReanswer={recommendation.data?.answersOutdated ? reanswer : undefined}
    />
  );
}

const DEFAULT_SORT: SortType = 'PRICE_ASC';

function listSortOf(params: URLSearchParams): SortType {
  return sortOf(params) ?? DEFAULT_SORT;
}

/**
 * 목록의 정렬·검색 조건은 주소에, 조건 패널을 펼쳤는지는 방문 기록 칸에 둔다.
 * 조건을 바꿀 때는 기록을 쌓지 않는다. 목록의 뒤로 버튼은 이전 조건이 아니라 들어오기 전 화면으로 간다.
 */
function useListState(search: string, defaultOs: string | null = null) {
  const navState = useHistoryState<NavState | null>();
  const state = useMemo<Omit<ProductListState, 'filterOpen'>>(() => {
    const parsed = new URLSearchParams(search);
    return { sort: listSortOf(parsed), condition: withOs(conditionOf(parsed), defaultOs) };
  }, [search, defaultOs]);

  // 늘 같은 함수여야 한다. 목록이 검색어 입력을 기다리는 effect 의 의존성으로 쓴다. 그래서 값은 호출할 때 주소에서 읽는다.
  const onChangeState = useCallback(
    (update: (previous: ProductListState) => ProductListState) => {
      const current = new URLSearchParams(window.location.search);
      const next = update({
        sort: listSortOf(current),
        condition: withOs(conditionOf(current), defaultOs),
        filterOpen: currentNavState().filterOpen === true,
      });
      for (const [key, value] of listEntries(next.sort, next.condition)) {
        if (value === null) {
          current.delete(key);
        } else {
          current.set(key, String(value));
        }
      }
      replace(`${window.location.pathname}?${current}`, { ...currentNavState(), filterOpen: next.filterOpen });
    },
    [defaultOs],
  );

  return { state: { ...state, filterOpen: navState?.filterOpen === true }, onChangeState, navState: navState ?? {} };
}

// 사양 대조 화면은 권장 사양에서 막 넘어왔을 때 한 번만 띄운다. 새로고침이나 뒤로 가기로 돌아오면 다시 띄우지 않는다.
// 그래서 권장 사양으로 제품을 찾아본 것은 여기서 한 번만 센다. 목록을 받지 못했으면 세지 않는다.
const finishSearching = (failed: boolean) => {
  if (!failed) {
    track('recommended_products_viewed', flowOf(new URLSearchParams(window.location.search)));
  }
  replace(`${window.location.pathname}${window.location.search}`, {
    ...currentNavState(),
    searching: false,
  });
};

/**
 * 맞춤 목록은 제품 추천 결과를 검색 조건으로 채운 목록이다. 볼 OS 의 제품 추천 결과로 검색 조건을 채운 주소를 만든다.
 * 주소의 OS 에 맞는 제품 추천 결과가 없으면(주소를 고쳤을 때) 첫 제품 추천 결과로 채운다.
 */
function withSpecCondition(params: URLSearchParams, specs: Spec[]): URLSearchParams {
  const os = matchedOsOf(params, specs);
  const spec = specs.find((each) => osValueOf(each) === os) ?? specs[0];
  const next = new URLSearchParams(params);
  if (spec === undefined) {
    return next;
  }
  for (const [key, value] of Object.entries(specCondition(spec))) {
    if (value === null) {
      next.delete(key);
    } else {
      next.set(key, String(value));
    }
  }
  return next;
}

function MatchedListPage({ params, search }: PageProps & { search: string }) {
  const recommendation = useRecommendation(params);
  const tiers = useFetched('cpu-tiers', fetchCpuTiers);
  const edits = useMemo(() => editsOf(new URLSearchParams(search)), [search]);
  const specs = useMemo(
    () => (recommendation.data?.specs ?? []).map((spec) => editedSpec(spec, edits, tiers.data)),
    [recommendation.data, edits, tiers.data],
  );
  // 제품 추천 결과 화면에서 오면 검색 조건이 채워져 있다. 맞춤 목록의 OS 는 탭이라 늘 있으니, OS 가 없으면
  // 채우지 않고 바로 들어온 주소(예전 공유 링크 등)다. 한 번 채운 뒤 그린다. 제품 추천 결과가 없으면 채울 것이 없다.
  const filled = params.has('os') || recommendation.data?.specs.length === 0;
  useEffect(() => {
    if (!filled && recommendation.data !== null) {
      replace(`${PATHS.matched}?${withSpecCondition(new URLSearchParams(search), specs)}`);
    }
  }, [filled, search, recommendation.data, specs]);
  useEffect(() => {
    const current = new URLSearchParams(search);
    const os = current.get('os');
    const cpuTier = current.get('cpuTier');
    const spec = specs.find((each) => osValueOf(each) === os);
    if (tiers.data === null || spec === undefined || cpuTier === null || validTier(tiers.data, os, cpuTier) !== null) {
      return;
    }
    const recommended = specCondition(spec);
    if (recommended.cpuTier === cpuTier) {
      return;
    }
    for (const key of ['cpuTier', 'gpuTier'] as const) {
      const value = recommended[key];
      if (value === null) {
        current.delete(key);
      } else {
        current.set(key, value);
      }
    }
    replace(`${PATHS.matched}?${current}`);
  }, [tiers.data, search, specs]);
  const { state, onChangeState, navState } = useListState(search, matchedOsOf(params, specs));
  const { category, purpose } = flowOf(params);

  if (category === null || purpose === null) {
    return <NotFound />;
  }
  if (recommendation.data === null) {
    return (
      <RecommendationStatus
        failed={recommendation.failed}
        error={recommendation.error}
        onRetry={recommendation.retry}
        restartTo={`${PATHS.intro}${query(flowEntries(flowOf(params)))}`}
        purpose={purpose}
      />
    );
  }

  if (!filled) {
    return (
      <RecommendationStatus
        failed={false}
        error={null}
        onRetry={recommendation.retry}
        restartTo={`${PATHS.intro}${query(flowEntries(flowOf(params)))}`}
        purpose={purpose}
      />
    );
  }

  // 앱 밖에서 바로 들어왔으면 답이 있을 때는 제품 추천 결과로, 없을 때는 기본 권장 사양 화면으로 보낸다.
  // 목록 조건은 권장 사양과 상관없어 뺀다.
  const resultParams = new URLSearchParams(params);
  for (const [key] of listEntries(null, conditionOf(params))) {
    resultParams.delete(key);
  }
  const baseline =
    Object.keys(answersOf(params)).length === 0 && navState.from !== 'result' && Object.keys(edits).length === 0;

  return (
    <ProductListView
      // 유형이 바뀌면 새로 그린다. 받아 둔 이전 목록이 새 결과처럼 보이지 않고 불러오는 중부터 시작한다.
      key={`MATCHED-${category}`}
      categoryCode={category}
      mode="MATCHED"
      specs={specs}
      baseline={baseline}
      bothOs={resultOsOf(params, specs) === 'BOTH'}
      backLabel={backLabelOf(navState.from ?? (baseline ? 'intro' : 'result'))}
      state={state}
      onChangeState={onChangeState}
      searching={navState.searching === true}
      onSearched={finishSearching}
      onBack={() =>
        goBack(baseline ? `${PATHS.intro}${query(flowEntries(flowOf(params)))}` : `${PATHS.result}?${resultParams}`)
      }
      onDetail={(id) => go(`/products/${id}`)}
      // 보고 있던 유형 그대로 연다. 맞춤 목록의 조건은 주소에 남아 있어 돌아오면 그대로다.
      onShowAll={() => go(`${PATHS.products}${query([['category', category]])}`)}
    />
  );
}

function AllListPage({ params, search }: PageProps & { search: string }) {
  const { state, onChangeState, navState } = useListState(search);
  const category = params.get('category');
  const onBack = () => goBack(PATHS.home);

  // 유형을 고르기 전에는 추천 흐름의 제품 선택과 같은 화면을 띄우고, 고르면 목록 화면으로 넘어간다.
  if (category === null) {
    return (
      <SelectionView
        categoryCode={null}
        eyebrow="제품 목록"
        back={{ label: backLabelOf(navState.from ?? 'home'), onClick: onBack }}
        onSelect={(code) => go(`${PATHS.products}${query([['category', code]])}`)}
      />
    );
  }
  // 유형 선택에서 왔으면 뒤로 가기는 그 선택 화면으로 돌아간다.
  const backLabel = navState.from === 'products' ? '← 제품 다시 고르기' : backLabelOf(navState.from ?? 'home');
  return (
    <ProductListView
      key={`ALL-${category}`}
      categoryCode={category}
      mode="ALL"
      specs={[]}
      backLabel={backLabel}
      state={state}
      onChangeState={onChangeState}
      searching={false}
      onSearched={finishSearching}
      onBack={onBack}
      onDetail={(id) => go(`/products/${id}`)}
      onShowAll={() => {}}
    />
  );
}

function DetailPage({ id }: { id: number | null }) {
  const navState = useHistoryState<NavState | null>();
  if (id === null) {
    return <NotFound />;
  }
  return (
    <ProductDetailView
      productId={id}
      notFound={<NotFound />}
      backLabel={backLabelOf(navState?.from ?? 'products')}
      onBack={() => goBack(PATHS.products)}
    />
  );
}

function FaqPage() {
  const navState = useHistoryState<NavState | null>();
  return (
    <FaqView
      categoryCode={null}
      purposeCode={null}
      backLabel={backLabelOf(navState?.from ?? 'home')}
      onBack={() => goBack(PATHS.home)}
    />
  );
}

// 주소에 없는 화면이거나 화면에 필요한 값이 빠졌다. fallback 이 어떤 경로에나 앱을 돌려주므로 여기서 가려낸다.
function NotFound() {
  // 경로는 있지만 값이 빠진 경우(/intro 만 연 경우 등) 제목이 그 화면 이름으로 남지 않게 한다.
  useEffect(() => {
    document.title = '페이지를 찾을 수 없습니다 — Devica';
    return () => {
      document.title = titleOf(window.location.pathname);
    };
  }, []);

  return (
    <section className="error-panel" aria-labelledby="not-found-title">
      <p className="error-panel__code">404</p>
      <h1 id="not-found-title">페이지를 찾을 수 없습니다</h1>
      <p className="error-panel__message">주소가 바뀌었거나 잘못 입력되었을 수 있습니다.</p>
      <button className="button button--primary" type="button" onClick={() => go(PATHS.home)}>
        처음으로
      </button>
    </section>
  );
}
