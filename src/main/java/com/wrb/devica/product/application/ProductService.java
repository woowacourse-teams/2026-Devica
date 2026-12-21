package com.wrb.devica.product.application;

import com.wrb.devica.category.domain.ProductCategoryCode;
import com.wrb.devica.common.config.CacheConfig;
import com.wrb.devica.common.exception.BusinessErrorCode;
import com.wrb.devica.common.exception.BusinessException;
import com.wrb.devica.product.application.dto.CpuTierResponse;
import com.wrb.devica.product.application.dto.GpuTierResponse;
import com.wrb.devica.product.application.dto.LaptopSearchCondition;
import com.wrb.devica.product.application.dto.PageCondition;
import com.wrb.devica.product.application.dto.ProductDetailResponse;
import com.wrb.devica.product.application.dto.ProductSummaryResponse;
import com.wrb.devica.product.application.dto.ProductSummaryRow;
import com.wrb.devica.product.application.dto.SpecMatchResponse;
import com.wrb.devica.product.domain.CpuTier;
import com.wrb.devica.product.domain.GpuTier;
import com.wrb.devica.product.domain.LaptopRepository;
import com.wrb.devica.product.domain.Os;
import com.wrb.devica.product.domain.Product;
import com.wrb.devica.product.domain.ProductOffer;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
@RequiredArgsConstructor
@Service
public class ProductService {

    private final LaptopRepository laptopRepository;
    private final LaptopQueryRepository laptopQueryRepository;
    private final ProductOfferService productOfferService;
    private final ProductImageUrlResolver imageUrlResolver;

    @Cacheable(cacheNames = CacheConfig.PRODUCT_LIST, condition = "#condition.keyword() == null", sync = true)
    public Slice<ProductSummaryResponse> findProductsByCategory(String categoryCode, LaptopSearchCondition condition,
                                                                PageCondition pageCondition) {
        validateCategoryExists(categoryCode);

        Slice<ProductSummaryRow> rows = laptopQueryRepository.findSummariesWithMinPrice(
            condition,
            pageCondition.sort(),
            PageRequest.of(pageCondition.page(), pageCondition.size())
        );

        return rows.map(row -> ProductSummaryResponse.from(
            row,
            imageUrlResolver.resolve(row.imageKey()),
            SpecMatchResponse.of(condition, row.matchBasis())
        ));
    }

    public Long findMinPrice(String categoryCode, LaptopSearchCondition condition) {
        validateCategoryExists(categoryCode);
        return laptopQueryRepository.findMinPrice(condition);
    }

    public List<String> findBrandsByCategory(String categoryCode, Os os) {
        validateCategoryExists(categoryCode);
        return laptopQueryRepository.findBrands(os);
    }

    public ProductDetailResponse findProductById(Long productId) {
        Product product = laptopRepository.findWithCpuById(productId)
            .orElseThrow(() -> new BusinessException(BusinessErrorCode.LAPTOP_NOT_FOUND));
        List<ProductOffer> offers = productOfferService.findDisplayedOffers(product.getId());
        String imageUrl = imageUrlResolver.resolve(product.getImageKey());
        return ProductDetailResponse.of(product, offers, imageUrl);
    }

    public List<CpuTierResponse> findCpuTiers() {
        return CpuTier.inOrder().stream()
            .map(CpuTierResponse::from)
            .toList();
    }

    public List<GpuTierResponse> findGpuTiers() {
        return GpuTier.inOrder().stream()
            .map(GpuTierResponse::from)
            .toList();
    }

    private void validateCategoryExists(String categoryCode) {
        ProductCategoryCode.from(categoryCode);
    }
}
