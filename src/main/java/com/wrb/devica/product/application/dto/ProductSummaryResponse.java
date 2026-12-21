package com.wrb.devica.product.application.dto;

import com.wrb.devica.product.domain.OfferStatus;
import java.util.List;

public record ProductSummaryResponse(
    Long id,
    String brand,
    String name,
    String imageUrl,
    Long minPrice,
    // minPrice 를 가져온 판매처의 상태. ON_SALE 이 아니면 판매 중인 곳이 없어 품절 전 마지막 가격이다. 가격이 없으면 null 이다.
    OfferStatus priceStatus,
    List<SpecItemResponse> specs,
    SpecMatchResponse specMatch
) {
    public static ProductSummaryResponse from(ProductSummaryRow row, String imageUrl, SpecMatchResponse specMatch) {
        return new ProductSummaryResponse(
            row.id(), row.brand(), row.name(), imageUrl, row.minPrice(), row.priceStatus(), row.specs(), specMatch);
    }
}
