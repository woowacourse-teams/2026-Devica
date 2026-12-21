package com.wrb.devica.product.presentation;

import com.wrb.devica.product.application.ProductImageUrlResolver;
import com.wrb.devica.product.application.ProductOfferService;
import com.wrb.devica.product.application.ProductService;
import com.wrb.devica.product.application.dto.CpuTierResponse;
import com.wrb.devica.product.application.dto.GpuTierResponse;
import com.wrb.devica.product.application.dto.LaptopSearchCondition;
import com.wrb.devica.product.application.dto.MinPriceResponse;
import com.wrb.devica.product.application.dto.PageCondition;
import com.wrb.devica.product.application.dto.ProductDetailResponse;
import com.wrb.devica.product.application.dto.ProductListResponse;
import com.wrb.devica.product.application.dto.ProductSummaryResponse;
import com.wrb.devica.product.domain.CpuTier;
import com.wrb.devica.product.domain.GpuTier;
import com.wrb.devica.product.domain.Os;
import com.wrb.devica.product.domain.Product;
import com.wrb.devica.product.domain.ProductOffer;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Slice;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@RestController
public class ProductController {

    private final ProductService productService;
    private final ProductOfferService productOfferService;
    private final ProductImageUrlResolver productImageUrlResolver;

    @GetMapping("/api/product-categories/{categoryCode}/products")
    public ResponseEntity<ProductListResponse> findProductsByCategory(
        @PathVariable String categoryCode,
        @Validated @ModelAttribute LaptopSearchCondition condition,
        @Validated @ModelAttribute PageCondition pageCondition
    ) {
        Slice<ProductSummaryResponse> productSlice = productService.findProductsByCategory(categoryCode,
            condition, pageCondition);
        ProductListResponse productListResponse = ProductListResponse.from(productSlice);
        return ResponseEntity.ok().body(productListResponse);
    }

    @GetMapping("/api/product-categories/{categoryCode}/products/min-price")
    public ResponseEntity<MinPriceResponse> findMinPrice(
        @PathVariable String categoryCode,
        @Validated @ModelAttribute LaptopSearchCondition condition
    ) {
        Long minPrice = productService.findMinPrice(categoryCode, condition);
        MinPriceResponse minPriceResponse = new MinPriceResponse(minPrice);
        return ResponseEntity.ok().body(minPriceResponse);
    }

    @GetMapping("/api/product-categories/{categoryCode}/brands")
    public ResponseEntity<List<String>> findBrandsByCategory(@PathVariable String categoryCode,
                                                             @RequestParam(required = false) Os os) {
        List<String> brandNames = productService.findBrandsByCategory(categoryCode, os);
        return ResponseEntity.ok().body(brandNames);
    }

    // 순서가 곧 등급 순서다. 목록의 CPU 필터는 고른 등급 이상을 찾는다
    @GetMapping("/api/cpu-tiers")
    public ResponseEntity<List<CpuTierResponse>> findCpuTiers() {
        List<CpuTierResponse> cpuTiers = CpuTier.inOrder().stream()
            .map(CpuTierResponse::from)
            .toList();
        return ResponseEntity.ok().body(cpuTiers);
    }

    @GetMapping("/api/gpu-tiers")
    public ResponseEntity<List<GpuTierResponse>> findGpuTiers() {
        List<GpuTierResponse> gpuTiers = GpuTier.inOrder().stream()
            .map(GpuTierResponse::from)
            .toList();
        return ResponseEntity.ok().body(gpuTiers);
    }

    @GetMapping("/api/products/{id}")
    public ResponseEntity<ProductDetailResponse> findProductById(@PathVariable Long id) {
        Product product = productService.findProductById(id);
        List<ProductOffer> offers = productOfferService.findDisplayedOffers(product.getId());
        String imageUrl = productImageUrlResolver.resolve(product.getImageKey());

        ProductDetailResponse productDetailResponse = ProductDetailResponse.of(product, offers, imageUrl);
        return ResponseEntity.ok().body(productDetailResponse);
    }
}
