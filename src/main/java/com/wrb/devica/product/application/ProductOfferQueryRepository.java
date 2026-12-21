package com.wrb.devica.product.application;

import com.wrb.devica.product.application.dto.PriceRefreshTarget;
import com.wrb.devica.product.domain.OfferStatus;
import com.wrb.devica.product.domain.ProductOffer;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface ProductOfferQueryRepository extends Repository<ProductOffer, Long> {

    @Query("""
        SELECT o.id, o.productId, p.code, o.externalItemId, o.purchaseUrl, o.price, o.status
        FROM ProductOffer o
        JOIN Product p ON p.id = o.productId
        WHERE o.seller = com.wrb.devica.product.domain.Seller.COUPANG
          AND o.status IN :statuses
          AND o.externalItemId IS NOT NULL AND TRIM(o.externalItemId) <> ''
        ORDER BY o.id
        """)
    List<PriceRefreshTarget> findCoupangPriceRefreshTargets(List<OfferStatus> statuses);
}
