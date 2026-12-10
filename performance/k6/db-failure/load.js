import http from 'k6/http';
import { url } from '../common/http.js';
import { userAgent } from '../common/measurement.js';
import { sessionList } from '../product-list/sessions.js';

// 예상 트래픽(ADR 0042)의 피크: 10분간 260명 중 첫 2분에 평균의 3배가 들어온다. 이 속도를 실험 내내 유지한다
const VISITS_PER_MINUTE = (260 / 10) * 3;
const SCALE = Number(__ENV.LOAD_SCALE || 1);
const DURATION = __ENV.DURATION || '15m';
// 커넥션 대기(30초)보다 길게 잡아, 서버의 500과 클라이언트 타임아웃을 구분한다
const TIMEOUT = '60s';

if (!(SCALE > 0)) {
  throw new Error('LOAD_SCALE은 0보다 큰 수여야 합니다.');
}

// 방문당 호출 수는 PostHog(프로젝트 638813, 2026-10-01~12-09, 페이지뷰 세션 504개) 실측을 화면별 API 호출로 옮긴 값이다.
// 시나리오 이름의 접두어가 묶음이다. nodb_ 는 DB를 읽지 않고, db_ 는 읽고, cache_ 는 캐시에 있으면 읽지 않는다
const APIS = {
  nodb_survey: { perVisit: 0.33, exec: 'survey' },
  nodb_recommendation: { perVisit: 0.52, exec: 'recommendation' },
  db_min_price: { perVisit: 1.12, exec: 'minPrice' },
  db_brands: { perVisit: 0.51, exec: 'brands' },
  db_product_detail: { perVisit: 0.19, exec: 'productDetail' },
  db_product_search: { perVisit: 0.01, exec: 'productSearch' },
  db_board_list: { perVisit: 0.38, exec: 'boardList' },
  db_board_post: { perVisit: 0.3, exec: 'boardPost' },
  db_board_comments: { perVisit: 0.3, exec: 'boardComments' },
  cache_product_list: { perVisit: 1.52, exec: 'productList' },
};

function scenario({ perVisit, exec }) {
  const perMinute = Math.max(1, Math.round(VISITS_PER_MINUTE * perVisit * SCALE));
  // 모든 요청이 제한 시간까지 붙잡혀도 예정된 요청을 보낼 만큼 VU를 둔다
  const vus = Math.ceil((perMinute / 60) * 65);

  return {
    executor: 'constant-arrival-rate',
    exec,
    rate: perMinute,
    timeUnit: '1m',
    duration: DURATION,
    // 종료 시 진행 중인 요청이 제한 시간(60초)까지 응답을 받도록 기다린다
    gracefulStop: '65s',
    preAllocatedVUs: vus,
    maxVUs: vus * 2,
  };
}

export const options = {
  scenarios: Object.fromEntries(Object.entries(APIS).map(([name, api]) => [name, scenario(api)])),
  // 장애 중 실패가 예상되므로 실패해도 멈추지 않는다
  thresholds: {},
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
};

const PURPOSES = ['BACKEND_DEVELOPMENT', 'FRONTEND_DEVELOPMENT', 'MOBILE_DEVELOPMENT', 'DESIGN'];
const RECOMMENDATION_ANSWERS = [
  'PREFERRED_OS=MACOS',
  'PROGRAMMING_LANGUAGE=JAVA_FAMILY',
  'IDE=JETBRAINS',
  'DEV_ENVIRONMENT_SETUP=DOCKER_FEW',
  'MULTI_APP_SLOWDOWN=SOMETIMES',
  'USAGE_PERIOD=THREE_TO_FOUR_YEARS',
].join('&');
// 검색어가 있는 목록은 캐시하지 않아(ProductService) 항상 DB를 읽는다
const KEYWORDS = ['맥북', '그램', '갤럭시북', '레노버', 'ASUS'];
// 제품 목록 테스트와 같은 조건(맞춤 목록 조합, 전체 목록, 정렬)을 쓴다
const SESSIONS = sessionList(1000);
const PAGES = [0, 1, 2];

function get(path, name) {
  return http.get(url(path), {
    // 보낸 시각을 요청마다 남긴다. 장애 구간을 보낸 시각으로 나누기 위해서다
    tags: { name, sent_ms: String(Date.now()) },
    timeout: TIMEOUT,
    redirects: 0,
    headers: { 'User-Agent': userAgent('db-failure') },
  });
}

function pick(list) {
  return list[Math.floor(Math.random() * list.length)];
}

function queryOf(params) {
  return Object.entries(params)
    .filter(([, value]) => value !== undefined && value !== null)
    .map(([key, value]) => `${key}=${encodeURIComponent(value)}`)
    .join('&');
}

// 장애 전에 한 번 제품 id와 게시글 id를 받아 둔다
export function setup() {
  const products = get('/api/product-categories/LAPTOP/products?page=0&size=50&sort=PRICE_ASC', 'setup products');
  const posts = get('/api/product-categories/LAPTOP/usage-purposes/BACKEND_DEVELOPMENT/posts?page=0&size=20', 'setup posts');
  const productIds = products.status === 200 ? products.json('content').map((product) => product.id) : [];
  const postIds = posts.status === 200 ? posts.json('content').map((post) => post.id) : [];
  if (productIds.length === 0 || postIds.length === 0) {
    throw new Error(`id를 받지 못했습니다. products=${products.status}, posts=${posts.status}`);
  }
  return { productIds, postIds };
}

export function survey() {
  get(`/api/usage-purposes/${pick(PURPOSES)}/survey`, 'GET survey');
}

export function recommendation() {
  get(`/api/usage-purposes/BACKEND_DEVELOPMENT/recommendation?${RECOMMENDATION_ANSWERS}`, 'GET recommendation');
}

export function minPrice() {
  get(`/api/product-categories/LAPTOP/products/min-price?${queryOf(pick(SESSIONS).spec)}`, 'GET min price');
}

export function brands() {
  get(`/api/product-categories/LAPTOP/brands?${queryOf({ os: pick(['MAC', 'WINDOWS', null]) })}`, 'GET brands');
}

export function productDetail({ productIds }) {
  get(`/api/products/${pick(productIds)}`, 'GET product detail');
}

export function productSearch() {
  get(`/api/product-categories/LAPTOP/products?${queryOf({ page: 0, size: 10, sort: 'PRICE_ASC', keyword: pick(KEYWORDS) })}`,
    'GET products (keyword)');
}

export function boardList() {
  get('/api/product-categories/LAPTOP/usage-purposes/BACKEND_DEVELOPMENT/posts?page=0&size=20', 'GET board posts');
}

export function boardPost({ postIds }) {
  get(`/api/board-posts/${pick(postIds)}`, 'GET board post');
}

export function boardComments({ postIds }) {
  get(`/api/board-posts/${pick(postIds)}/comments`, 'GET board comments');
}

export function productList() {
  const { spec, sort } = pick(SESSIONS);
  get(`/api/product-categories/LAPTOP/products?${queryOf({ ...spec, sort, page: pick(PAGES), size: 10 })}`,
    'GET products');
}
