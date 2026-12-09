import { cleanup, render, screen, within } from '@testing-library/react';
import { afterEach, expect, test, vi } from 'vitest';
import { ProductDetailView } from '../src/ProductDetailView';
import type { Offer, ProductDetail } from '../src/products';

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

function quote(overrides: Partial<Offer> = {}): Offer {
  return {
    id: 10,
    name: '쿠팡',
    price: 1_000_000,
    purchaseUrl: 'https://example.test/product',
    checkedAt: '2026-10-30',
    ...overrides,
  };
}

async function show(offers: Offer[]) {
  const product: ProductDetail = {
    id: 1,
    brand: '검증용',
    name: '테스트 노트북',
    code: 'TEST-1',
    imageUrl: null,
    description: null,
    specs: [],
    offers,
  };
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => ({ ok: true, json: async () => product })),
  );
  render(<ProductDetailView productId={1} notFound={null} backLabel="목록으로" onBack={vi.fn()} />);
  await screen.findByRole('heading', { name: product.name });
}

test('판매처 가격을 비교하고 동률은 ID 순으로 확인일·링크와 함께 표시한다', async () => {
  // given
  const offers: Offer[] = [
    quote({ id: 2, name: '학생복지스토어', price: 900_000 }),
    quote(),
    quote({ id: 1, name: 'Apple 공홈', price: 900_000, purchaseUrl: 'https://example.test/apple' }),
  ];

  // when
  await show(offers);

  // then
  const rows = screen.getAllByRole('listitem');
  expect(rows).toHaveLength(offers.length);
  expect(within(rows[0]).getByText('Apple 공홈')).toBeTruthy();
  expect(within(rows[1]).getByText('학생복지스토어')).toBeTruthy();
  expect(within(rows[2]).getByText('쿠팡')).toBeTruthy();
  expect(document.querySelector('.product-detail__source')?.textContent).toBe('Apple 공홈');
  expect(document.querySelector('.product-detail__price strong')?.textContent).toBe('900,000원');
  const link = within(rows[0]).getByRole('link', { name: 'Apple 공홈 판매처 보기 (새 창)' });
  expect(link.textContent).toContain('판매처 보기');
  expect(link.getAttribute('href')).toBe('https://example.test/apple');
  expect(link.getAttribute('rel')).toContain('noopener');
  expect(within(rows[1]).getByRole('link', { name: '학생복지스토어 판매처 보기 (새 창)' })).toBeTruthy();
  expect(rows.map((row) => row.querySelector('time')?.getAttribute('datetime'))).toEqual(
    offers.map((offer) => offer.checkedAt),
  );
});

test('당근은 미개봉 참고가와 검색 이동을 안내하고 통합 최저가에 포함한다', async () => {
  // given
  const searchUrl = 'https://www.daangn.com/kr/search/buy-sell/?q=MacBook';
  const offers = [quote({ name: '당근', price: 800_000, purchaseUrl: searchUrl }), quote()];

  // when
  await show(offers);

  // then
  const row = within(screen.getAllByRole('listitem')[0]);
  expect(row.getByText('미개봉 매물 참고가 · 검색 결과로 이동')).toBeTruthy();
  expect(row.getByRole('link', { name: '당근 판매처 보기 (새 창)' }).getAttribute('href')).toBe(searchUrl);
  expect(document.querySelector('.product-detail__price strong')?.textContent).toBe('800,000원');
  expect(document.querySelector('.product-detail__source')?.textContent).toBe('당근');
  expect(screen.getAllByText('미개봉 매물 참고가 · 검색 결과로 이동')).toHaveLength(1);
});

test('확인일이 없는 응답은 날짜를 추정하지 않고 판매처 링크를 제공한다', async () => {
  // when
  await show([{ name: '쿠팡', price: 1_000_000, purchaseUrl: 'https://example.test/legacy' }]);

  // then
  const row = within(screen.getByRole('listitem'));
  expect(row.getByText('확인일 미기록')).toBeTruthy();
  expect(row.getByRole('link', { name: '쿠팡 판매처 보기 (새 창)' })).toBeTruthy();
});

test('판매처가 없으면 가격과 구매 링크를 만들지 않는다', async () => {
  // when
  await show([]);

  // then
  expect(screen.getByText('가격 정보 없음')).toBeTruthy();
  expect(screen.getByText('판매 중인 곳이 없습니다.')).toBeTruthy();
  expect(screen.queryByRole('link')).toBeNull();
});

test('날짜가 null이어도 확인일 미기록으로 표시한다', async () => {
  // when
  await show([quote({ checkedAt: null })]);

  // then
  expect(screen.getByText('확인일 미기록')).toBeTruthy();
  expect(document.querySelector('time')).toBeNull();
});

test.each(['javascript:alert(1)', 'data:text/html,test', '/product', '//example.test/product', '잘못된 주소'])(
  '웹 절대 주소가 아닌 URL은 링크로 제공하지 않는다: %s',
  async (purchaseUrl) => {
    // when
    await show([quote({ purchaseUrl })]);

    // then
    expect(screen.queryByRole('link')).toBeNull();
    expect(screen.getByText('링크 확인 필요')).toBeTruthy();
  },
);

test('HTTP 링크도 제공하고 확인 날짜를 브라우저 시간대로 변환하지 않는다', async () => {
  // when
  await show([quote({ purchaseUrl: 'http://example.test/product', checkedAt: '2026-01-01' })]);

  // then
  expect(screen.getByRole('link').getAttribute('href')).toBe('http://example.test/product');
  const date = document.querySelector('time');
  expect(date?.textContent).toBe('2026-01-01');
  expect(date?.getAttribute('datetime')).toBe('2026-01-01');
});

test('판매 중인 곳이 있으면 더 싼 일시품절 판매처는 아래에 상태·마지막 가격과 함께 두고 최저가로 견주지 않는다', async () => {
  // given
  const offers: Offer[] = [
    quote({ id: 1, name: '학생복지스토어', price: 3_700_000, status: 'ON_SALE' }),
    quote({ id: 2, name: '쿠팡', price: 3_500_000, status: 'TEMPORARILY_SOLD_OUT' }),
  ];

  // when
  await show(offers);

  // then
  const rows = screen.getAllByRole('listitem');
  expect(within(rows[0]).getByText('학생복지스토어')).toBeTruthy();
  expect(within(rows[0]).queryByText('일시품절')).toBeNull();
  const soldOut = within(rows[1]);
  expect(soldOut.getByText('쿠팡')).toBeTruthy();
  expect(soldOut.getByText('일시품절')).toBeTruthy();
  expect(soldOut.getByText('품절 전 마지막으로 확인한 가격')).toBeTruthy();
  expect(soldOut.getByText('3,500,000원')).toBeTruthy();
  expect(soldOut.queryByText('최저가')).toBeNull();
  const link = soldOut.getByRole('link', { name: '쿠팡 판매처 보기 (일시품절, 새 창)' });
  expect(link.className).not.toContain('button--primary');
  expect(document.querySelector('.product-detail__price strong')?.textContent).toBe('3,700,000원');
  expect(document.querySelector('.product-detail__source')?.textContent).toBe('학생복지스토어');
});

test.each(['SOLD_OUT', 'DISCONTINUED'] as const)(
  '%s 판매처는 단종 표시와 품절 전 마지막 가격을 함께 보여 준다',
  async (status) => {
    // when
    await show([
      quote({ id: 1, name: '당근', price: 1_500_000, status: 'ON_SALE' }),
      quote({ id: 2, name: '쿠팡', price: 1_000_000, status }),
    ]);

    // then
    const rows = screen.getAllByRole('listitem');
    const soldOut = within(rows[1]);
    expect(soldOut.getByText('단종')).toBeTruthy();
    expect(soldOut.getByText('품절 전 마지막으로 확인한 가격')).toBeTruthy();
    expect(soldOut.getByText('1,000,000원')).toBeTruthy();
    expect(soldOut.getByRole('link', { name: '쿠팡 판매처 보기 (단종, 새 창)' })).toBeTruthy();
    expect(document.querySelector('.product-detail__source')?.textContent).toBe('당근');
    expect(document.querySelector('.product-detail__price strong')?.textContent).toBe('1,500,000원');
  },
);

test('판매 중인 곳이 없으면 품절 전 마지막 가격 중 가장 싼 곳을 그 상태와 함께 최저가로 보여 준다', async () => {
  // when
  await show([
    quote({ id: 1, name: '학생복지스토어', price: 1_300_000, status: 'TEMPORARILY_SOLD_OUT' }),
    quote({ id: 2, name: '쿠팡', price: 1_100_000, status: 'SOLD_OUT' }),
  ]);

  // then
  expect(document.querySelector('.product-detail__price strong')?.textContent).toBe('1,100,000원');
  expect(document.querySelector('.product-detail__source')?.textContent).toBe('쿠팡단종');
  const rows = screen.getAllByRole('listitem');
  expect(within(rows[0]).getByText('최저가')).toBeTruthy();
  expect(within(rows[0]).getByRole('link').className).not.toContain('button--primary');
});

test('품절 전 가격이 같으면 재입고될 수 있는 일시품절 판매처를 먼저 보여 준다', async () => {
  // when
  await show([
    quote({ id: 1, name: '쿠팡', status: 'SOLD_OUT' }),
    quote({ id: 2, name: '학생복지스토어', status: 'TEMPORARILY_SOLD_OUT' }),
  ]);

  // then
  const rows = screen.getAllByRole('listitem');
  expect(within(rows[0]).getByText('학생복지스토어')).toBeTruthy();
  expect(document.querySelector('.product-detail__sold-out')?.textContent).toBe('일시품절');
});

test('판매처가 모두 일시품절이어도 마지막 확인 가격을 최저가로 보여 준다', async () => {
  // when
  await show([quote({ price: 1_200_000, status: 'TEMPORARILY_SOLD_OUT' })]);

  // then
  expect(document.querySelector('.product-detail__price strong')?.textContent).toBe('1,200,000원');
  expect(document.querySelector('.product-detail__sold-out')?.textContent).toBe('일시품절');
  expect(screen.queryByText('판매 중인 곳이 없습니다.')).toBeNull();
  expect(screen.queryByText('가격 정보 없음')).toBeNull();
});

test('판매 중인 판매처가 최저가이면 최저가 영역에 일시품절 표시를 붙이지 않는다', async () => {
  // when
  await show([
    quote({ id: 1, status: 'TEMPORARILY_SOLD_OUT', price: 1_100_000 }),
    quote({ id: 2, name: '당근', price: 900_000 }),
  ]);

  // then
  expect(document.querySelector('.product-detail__source')?.textContent).toBe('당근');
  expect(document.querySelector('.product-detail__sold-out')).toBeNull();
});

test('가격이 같으면 판매 중인 판매처를 일시품절 판매처보다 먼저 보여 준다', async () => {
  // when
  await show([
    quote({ id: 1, name: '쿠팡', status: 'TEMPORARILY_SOLD_OUT' }),
    quote({ id: 2, name: '학생복지스토어', status: 'ON_SALE' }),
  ]);

  // then
  const rows = screen.getAllByRole('listitem');
  expect(within(rows[0]).getByText('학생복지스토어')).toBeTruthy();
  expect(within(rows[1]).getByText('쿠팡')).toBeTruthy();
  expect(document.querySelector('.product-detail__source')?.textContent).toBe('학생복지스토어');
  expect(within(rows[0]).getByRole('link').className).toContain('button--primary');
});

test.each([
  ['없는 제품이면 404 화면을 보여 준다', 'LAPTOP_NOT_FOUND', '없는 페이지'],
  [
    '다른 404 는 다시 시도 안내를 보여 준다',
    'NOT_FOUND',
    '제품 정보를 불러오지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
  ],
])('%s', async (_, code, shown) => {
  // given
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => ({ ok: false, status: 404, json: async () => ({ code, message: '' }) })),
  );

  // when
  render(<ProductDetailView productId={1} notFound={<p>없는 페이지</p>} backLabel="목록으로" onBack={vi.fn()} />);

  // then
  expect(await screen.findByText(shown)).toBeTruthy();
});
