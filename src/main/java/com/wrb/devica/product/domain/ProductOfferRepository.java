package com.wrb.devica.product.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ProductOfferRepository extends JpaRepository<ProductOffer, Long> {

    List<ProductOffer> findAllByProductIdOrderByPriceAscIdAsc(Long productId);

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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<ProductOffer> findAllByProductIdOrderByIdAsc(Long productId);
}
