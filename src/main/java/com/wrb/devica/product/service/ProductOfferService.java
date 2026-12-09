package com.wrb.devica.product.service;

import com.wrb.devica.common.config.CacheConfig;
import com.wrb.devica.product.domain.OfferStatus;
import com.wrb.devica.product.domain.ProductOffer;
import com.wrb.devica.product.domain.Seller;
import com.wrb.devica.product.dto.PriceRefreshTarget;
import com.wrb.devica.product.repository.ProductMinPriceRepository;
import com.wrb.devica.product.repository.ProductOfferRepository;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
@RequiredArgsConstructor
@Service
public class ProductOfferService {

    private static final List<OfferStatus> REFRESHABLE_STATUSES =
        List.of(OfferStatus.ON_SALE, OfferStatus.TEMPORARILY_SOLD_OUT);

    private final ProductOfferRepository productOfferRepository;
    private final ProductMinPriceRepository productMinPriceRepository;

    // 상세에 보여줄 판매처. 일시품절 판매처는 마지막 확인 가격과 함께 보여주고, 품절·단종 판매처는 뺀다.
    public List<ProductOffer> findDisplayedOffers(Long productId) {
        return productOfferRepository.findAllByProductIdAndStatusInOrderByPriceAscIdAsc(
            productId, List.of(OfferStatus.ON_SALE, OfferStatus.TEMPORARILY_SOLD_OUT));
    }

    // 일시품절은 재입고될 수 있어 갱신 대상에 넣는다. 품절·단종은 판매가 끝나 확인하지 않는다.
    public List<PriceRefreshTarget> findCoupangPriceRefreshTargets() {
        return productOfferRepository.findCoupangPriceRefreshTargets(REFRESHABLE_STATUSES);
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.PRODUCT_LIST, allEntries = true, condition = "#result.changesMinPrice()")
    public PriceRefreshResult refreshCoupangPrice(PriceRefreshTarget target, long price, LocalDate checkedAt) {
        validatePriceRefresh(price, checkedAt);
        ProductOffer offer = findUnchangedTarget(target, checkedAt);
        if (offer == null) {
            return PriceRefreshResult.SKIPPED;
        }
        return refreshOfferPrice(offer, price, checkedAt);
    }

    private void validatePriceRefresh(long price, LocalDate checkedAt) {
        if (price <= 0 || checkedAt == null) {
            throw new IllegalArgumentException("확인한 가격은 양수이고 확인 날짜가 있어야 합니다.");
        }
    }

    private PriceRefreshResult refreshOfferPrice(ProductOffer offer, long price, LocalDate checkedAt) {
        boolean restored = offer.getStatus() == OfferStatus.TEMPORARILY_SOLD_OUT;
        boolean priceChanged = offer.getPrice() != price;
        offer.refreshPrice(price, checkedAt);
        if (priceChanged || restored) {
            refreshMinPrice(offer);
        }
        return determinePriceRefreshResult(restored, priceChanged);
    }

    private PriceRefreshResult determinePriceRefreshResult(boolean restored, boolean priceChanged) {
        if (restored) {
            return PriceRefreshResult.RESTORED;
        }
        if (priceChanged) {
            return PriceRefreshResult.UPDATED;
        }
        return PriceRefreshResult.UNCHANGED;
    }

    private ProductOffer findUnchangedTarget(PriceRefreshTarget target, LocalDate observedAt) {
        ProductOffer offer = findLockedOffer(target);
        if (!isUnchangedTarget(offer, target, observedAt)) {
            return null;
        }
        return offer;
    }

    private ProductOffer findLockedOffer(PriceRefreshTarget target) {
        // 같은 제품의 오퍼 갱신과 최저가 계산을 직렬화한다. API 호출은 트랜잭션 밖에서 한다.
        return productOfferRepository.findAllByProductIdOrderByIdAsc(target.productId()).stream()
            .filter(candidate -> candidate.getId().equals(target.offerId()))
            .findFirst()
            .orElse(null);
    }

    private boolean isUnchangedTarget(ProductOffer offer, PriceRefreshTarget target, LocalDate observedAt) {
        return offer != null && offer.getSeller() == Seller.COUPANG
            && REFRESHABLE_STATUSES.contains(offer.getStatus())
            && offer.getStatus() == target.status() && offer.getPrice() == target.price()
            && hasMatchingVendorItem(offer, target)
            && offer.getPurchaseUrl().equals(target.purchaseUrl())
            && !isCheckedAfter(offer, observedAt);
    }

    private boolean hasMatchingVendorItem(ProductOffer offer, PriceRefreshTarget target) {
        return target.vendorItemId() != null && !target.vendorItemId().isBlank()
            && target.vendorItemId().equals(offer.getExternalItemId());
    }

    private boolean isCheckedAfter(ProductOffer offer, LocalDate observedAt) {
        return offer.getCheckedAt() != null && offer.getCheckedAt().isAfter(observedAt);
    }

    private void refreshMinPrice(ProductOffer offer) {
        productOfferRepository.flush();
        productMinPriceRepository.refresh(offer.getProductId());
    }

    public enum PriceRefreshResult {
        UPDATED,
        UNCHANGED,
        RESTORED,
        SKIPPED;

        public boolean changesMinPrice() {
            return this == UPDATED || this == RESTORED;
        }
    }
}
