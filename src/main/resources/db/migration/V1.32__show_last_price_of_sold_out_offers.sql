-- 판매처 상태를 일시품절과 품절로 나누고, 품절된 판매처도 품절 전 마지막 가격을 보여주도록 제품별 가격을 다시 계산한다.
-- 일시품절(TEMPORARILY_SOLD_OUT): 재입고될 수 있어 가격을 계속 확인한다.
-- 품절(SOLD_OUT): 판매처에서 판매가 끝나 가격을 확인하지 않고, 마지막 가격을 그대로 둔다.

-- 목록 가격을 가져온 판매처의 상태. ON_SALE 이 아니면 판매 중인 곳이 없어 품절 전 마지막 가격을 보여준다는 뜻이다.
-- DDL 은 트랜잭션을 끝내므로 데이터 변경 전에 따로 둔다.
ALTER TABLE product_min_price
    ADD COLUMN status VARCHAR(30) NOT NULL DEFAULT 'ON_SALE' AFTER min_price;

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

-- 애플리케이션의 ProductMinPriceRepository와 같은 기준이다.
-- 판매 중인 판매처가 있으면 그중 최저가를 쓰고, 품절·단종 판매처의 가격은 비교하지 않는다.
-- 판매 중인 곳이 없으면 품절 전 마지막 가격 중 최저가를 쓴다. 같은 가격이면 재입고될 수 있는 일시품절을 먼저 둔다.
DELETE FROM product_min_price;

INSERT INTO product_min_price (product_id, min_price, status)
SELECT product_id, price, status
FROM (
    SELECT product_id, price, status,
           ROW_NUMBER() OVER (
               PARTITION BY product_id
               ORDER BY status <> 'ON_SALE', price, status <> 'TEMPORARILY_SOLD_OUT', id
           ) AS price_rank
    FROM product_offer
) ranked
WHERE price_rank = 1;

COMMIT;
