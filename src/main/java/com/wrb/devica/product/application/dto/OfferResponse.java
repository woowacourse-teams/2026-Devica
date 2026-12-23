package com.wrb.devica.product.application.dto;

import com.wrb.devica.product.domain.OfferStatus;
import com.wrb.devica.product.domain.ProductOffer;
import java.time.LocalDate;

public record OfferResponse(
    String name,
    long price,
    String purchaseUrl,
    LocalDate checkedAt,
    Long id,
    // ON_SALE 이 아니면 price 는 품절 전 마지막으로 확인한 가격이다.
    OfferStatus status
) {
    public static OfferResponse from(ProductOffer offer) {
        return new OfferResponse(
            offer.getName(),
            offer.getPrice(),
            offer.getPurchaseUrl(),
            offer.getCheckedAt(),
            offer.getId(),
            offer.getStatus()
        );
    }
}
