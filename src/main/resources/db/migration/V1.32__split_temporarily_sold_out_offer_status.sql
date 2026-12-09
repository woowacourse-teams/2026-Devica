-- 판매처 상태를 일시품절과 품절로 나누고, 모든 제품의 최저가를 새 기준으로 다시 계산한다.
-- 일시품절(TEMPORARILY_SOLD_OUT): 재입고될 수 있어 가격을 계속 확인하고, 마지막 확인 가격을 최저가에 포함한다.
-- 품절(SOLD_OUT): 판매처에서 판매가 끝나 가격을 확인하지 않고, 최저가에서 뺀다.
START TRANSACTION;

-- 숨김(HIDDEN)은 더 이상 쓰지 않는다. 다시 확인하면 복구되던 상태라 일시품절로 옮긴다.
UPDATE product_offer
SET status = 'TEMPORARILY_SOLD_OUT',
    updated_at = CURRENT_TIMESTAMP
WHERE status = 'HIDDEN';

-- V1.29에서 품절 처리한 쿠팡 판매처 중 재입고될 수 있는 4개를 일시품절로 바꾼다.
-- MDE14KH/A, NT960UJH-X72A는 판매가 끝나 품절로 둔다. 가격과 가격 확인일은 바꾸지 않는다.
UPDATE product_offer o
JOIN product p ON p.id = o.product_id
SET o.status = 'TEMPORARILY_SOLD_OUT',
    o.updated_at = CURRENT_TIMESTAMP
WHERE o.seller = 'COUPANG'
  AND o.status = 'SOLD_OUT'
  AND (p.code, o.external_item_id) IN (
      ('Z1KN0001E', '94002473487'),
      ('Z1MM001CH', '95050035747'),
      ('MGEC4KH/A', '94919837921'),
      ('83LU000UKR', '92932462159')
  );

-- 애플리케이션의 ProductMinPriceRepository와 같은 기준이다. 품절·단종 판매처는 제외한다.
-- 판매 중이거나 일시품절인 판매처가 없는 제품은 최저가 행을 두지 않는다.
DELETE FROM product_min_price;

INSERT INTO product_min_price (product_id, min_price)
SELECT product_id, MIN(price)
FROM product_offer
WHERE status IN ('ON_SALE', 'TEMPORARILY_SOLD_OUT')
GROUP BY product_id;

COMMIT;
