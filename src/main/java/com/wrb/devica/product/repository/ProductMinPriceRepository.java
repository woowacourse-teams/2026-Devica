package com.wrb.devica.product.repository;

import com.wrb.devica.product.domain.ProductMinPrice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductMinPriceRepository extends JpaRepository<ProductMinPrice, Long> {

    @Modifying
    @Query(value = "DELETE FROM product_min_price WHERE product_id = :productId", nativeQuery = true)
    void deleteForProduct(@Param("productId") Long productId);

    // 판매 중인 판매처가 있으면 그중 최저가를 쓰고, 품절·단종 판매처의 가격은 비교하지 않는다.
    // 판매 중인 곳이 없으면 일시품절·품절·단종 판매처의 품절 전 마지막 가격 중 최저가를 쓴다. 같은 가격이면 재입고될 수 있는 일시품절을 먼저 둔다.
    // V1.32 마이그레이션의 전체 재계산과 같은 순서다.
    @Modifying
    @Query(value = """
        INSERT INTO product_min_price (product_id, min_price, status)
        SELECT product_id, price, status
        FROM product_offer
        WHERE product_id = :productId
        ORDER BY status <> 'ON_SALE', price, status <> 'TEMPORARILY_SOLD_OUT', id
        LIMIT 1
        """, nativeQuery = true)
    void insertForProduct(@Param("productId") Long productId);

    default void refresh(Long productId) {
        deleteForProduct(productId);
        insertForProduct(productId);
    }
}
