package com.wrb.devica.product.domain;

public record PriceRefreshTarget(Long offerId, Long productId, String productCode, String vendorItemId,
                                 String purchaseUrl, long price, OfferStatus status) {
}
