package com.wrb.devica.product.domain;

public enum OfferStatus {

    ON_SALE,
    // 일시품절. 재입고될 수 있어 가격을 계속 확인하고, 마지막 확인 가격을 최저가에 포함한다.
    TEMPORARILY_SOLD_OUT,
    // 품절. 판매처에서 판매가 끝나 가격을 확인하지 않고, 최저가와 상세 판매처에서 뺀다.
    SOLD_OUT,
    DISCONTINUED
}
