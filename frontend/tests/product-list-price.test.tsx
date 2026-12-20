import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, expect, test, vi } from 'vitest';
import { forget } from '../src/fetched';
import { ProductListView } from '../src/ProductListView';
import { EMPTY_CONDITION, type OfferStatus, type Product } from '../src/products';

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

async function show(price: number | null, priceStatus: OfferStatus | null = price === null ? null : 'ON_SALE') {
  forget('products:LAPTOP?sort=PRICE_ASC');
  const product: Product = {
    id: 1,
    brand: '검증용',
    name: '테스트 노트북',
    imageUrl: null,
    specs: [],
    minPrice: price,
    priceStatus,
    specMatch: null,
  };
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string) => ({
      ok: true,
      json: async () => (url.includes('/products?') ? { content: [product], hasNext: false } : []),
    })),
  );
  render(
    <ProductListView
      categoryCode="LAPTOP"
      mode="ALL"
      specs={[]}
      backLabel="뒤로"
      state={{ sort: 'PRICE_ASC', condition: EMPTY_CONDITION, filterOpen: false }}
      searching={false}
      onChangeState={vi.fn()}
      onSearched={vi.fn()}
      onBack={vi.fn()}
      onDetail={vi.fn()}
      onShowAll={vi.fn()}
    />,
  );
  await screen.findByRole('heading', { name: product.name });
}

test('목록에 대표 가격과 상세 링크를 표시한다', async () => {
  // when
  await show(900_000);

  // then
  expect(screen.getByText('900,000원')).toBeTruthy();
  expect(screen.getByRole('link', { name: /테스트 노트북/ }).getAttribute('href')).toBe('/products/1');
  expect(screen.queryByText('판매처 정보 없음')).toBeNull();
});

test('가격이 없는 제품에는 가격 정보 없음을 표시한다', async () => {
  // when
  await show(null);

  // then
  expect(screen.getByText('가격 정보 없음')).toBeTruthy();
});

test.each([
  ['TEMPORARILY_SOLD_OUT', '일시품절'],
  ['SOLD_OUT', '단종'],
  ['DISCONTINUED', '단종'],
] as const)('판매 중인 곳이 없어 %s 판매처의 품절 전 가격이면 가격 옆에 %s 표시를 붙인다', async (status, label) => {
  // when
  await show(1_200_000, status);

  // then
  expect(screen.getByText('1,200,000원')).toBeTruthy();
  expect(document.querySelector('.product-card__sold-out')?.textContent).toBe(label);
});

test('판매 중인 가격에는 품절 표시를 붙이지 않는다', async () => {
  // when
  await show(900_000, 'ON_SALE');

  // then
  expect(document.querySelector('.product-card__sold-out')).toBeNull();
});
