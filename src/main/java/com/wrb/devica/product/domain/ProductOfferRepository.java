package com.wrb.devica.product.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface ProductOfferRepository extends JpaRepository<ProductOffer, Long> {

    List<ProductOffer> findAllByProductIdOrderByPriceAscIdAsc(Long productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<ProductOffer> findAllByProductIdOrderByIdAsc(Long productId);
}
