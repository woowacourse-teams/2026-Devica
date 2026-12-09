package com.wrb.devica.product.domain;

public enum OfferStatus {

    // 판매 중. 판매 중인 판매처가 있으면 목록 가격은 이 상태의 최저가만 비교한다.
    ON_SALE,
    // 일시품절. 재입고될 수 있어 가격을 계속 확인한다. 상세에 마지막 가격을 표시하고,
    // 판매 중인 판매처가 없으면 목록 가격 후보에 포함한다.
    TEMPORARILY_SOLD_OUT,
    // 품절. 판매가 끝나 가격 갱신은 하지 않으며 상세에 마지막 가격을 표시한다.
    // 판매 중인 판매처가 없으면 목록 가격 후보에 포함한다.
    SOLD_OUT,
    // 단종. 품절과 같이 다룬다.
    DISCONTINUED
}
