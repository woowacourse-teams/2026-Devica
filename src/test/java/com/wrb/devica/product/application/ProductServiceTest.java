package com.wrb.devica.product.application;

import static com.wrb.devica.fixture.CpuFixture.cpu;
import static com.wrb.devica.fixture.GpuFixture.gpu;
import static com.wrb.devica.fixture.LaptopFixture.laptop;
import static com.wrb.devica.fixture.LaptopSearchConditionFixture.condition;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.wrb.devica.category.domain.ProductCategory;
import com.wrb.devica.category.domain.ProductCategoryCode;
import com.wrb.devica.category.domain.ProductCategoryRepository;
import com.wrb.devica.common.JpaSliceTest;
import com.wrb.devica.common.exception.BusinessErrorCode;
import com.wrb.devica.common.exception.BusinessException;
import com.wrb.devica.fixture.LaptopFixture.LaptopBuilder;
import com.wrb.devica.product.application.dto.PageCondition;
import com.wrb.devica.product.application.dto.ProductDetailResponse;
import com.wrb.devica.product.domain.Cpu;
import com.wrb.devica.product.domain.CpuRepository;
import com.wrb.devica.product.domain.Gpu;
import com.wrb.devica.product.domain.GpuRepository;
import com.wrb.devica.product.domain.Laptop;
import com.wrb.devica.product.domain.LaptopRepository;
import com.wrb.devica.product.infrastructure.persistence.QuerydslLaptopQueryRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@JpaSliceTest
@Import({ProductService.class, ProductOfferService.class, ProductImageUrlResolver.class,
    QuerydslLaptopQueryRepository.class})
class ProductServiceTest {

    @Autowired
    private ProductCategoryRepository productCategoryRepository;

    @Autowired
    private CpuRepository cpuRepository;

    @Autowired
    private GpuRepository gpuRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private LaptopRepository laptopRepository;

    private ProductCategory category;

    private Cpu cpu;

    private Gpu gpu;
    @Autowired
    private ProductService productService;

    @BeforeEach
    void setUpCategory() {
        category = productCategoryRepository.save(ProductCategory.from(ProductCategoryCode.LAPTOP));
        cpu = saveCpu();
        gpu = gpuRepository.save(gpu().build());
    }

    @Test
    void 없는_카테고리로_목록을_조회하면_예외가_발생한다() {
        // when & then
        assertThatThrownBy(() -> productService.findProductsByCategory("UNKNOWN",
            condition().build(), new PageCondition(0, 10, null)))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).getErrorCode())
            .isEqualTo(BusinessErrorCode.PRODUCT_CATEGORY_NOT_FOUND);
    }

    @Test
    void 없는_카테고리로_최저가를_조회하면_예외가_발생한다() {
        // when & then
        assertThatThrownBy(() -> productService.findMinPrice("UNKNOWN", condition().build()))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).getErrorCode())
            .isEqualTo(BusinessErrorCode.PRODUCT_CATEGORY_NOT_FOUND);
    }

    @Test
    void 없는_카테고리로_브랜드를_조회하면_예외가_발생한다() {
        // when & then
        assertThatThrownBy(() -> productService.findBrandsByCategory("UNKNOWN", null))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).getErrorCode())
            .isEqualTo(BusinessErrorCode.PRODUCT_CATEGORY_NOT_FOUND);
    }

    @Test
    void 상세를_조회하면_제품_정보를_담아_반환한다() {
        // given
        Laptop laptop = laptopOf(laptop().name("노트북"));
        entityManager.flush();
        entityManager.clear();

        // when
        ProductDetailResponse found = productService.findProductById(laptop.getId());

        // then
        assertThat(found.name()).isEqualTo("노트북");
    }

    @Test
    void 없는_id로_상세를_조회하면_예외가_발생한다() {
        //given
        entityManager.flush();
        entityManager.clear();

        // when & then
        assertThatThrownBy(() -> productService.findProductById(-1L))
            .isInstanceOf(BusinessException.class)
            .extracting(exception -> ((BusinessException) exception).getErrorCode())
            .isEqualTo(BusinessErrorCode.LAPTOP_NOT_FOUND);
    }

    private Cpu saveCpu() {
        return cpuRepository.save(cpu().build());
    }

    private Laptop laptopOf(LaptopBuilder builder) {
        return laptopRepository.save(builder.category(category).cpu(cpu).gpu(gpu).build());
    }
}
