package com.wrb.devica.product.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductMinPrice {

    @Id
    @Column(name = "product_id")
    private Long productId;

    @Column(name = "min_price", nullable = false)
    private long minPrice;

    // minPrice 를 가져온 판매처의 상태. ON_SALE 이 아니면 판매 중인 곳이 없어 품절 전 마지막 가격을 대신 보여준다는 뜻이다.
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private OfferStatus status;
}
