package com.wrb.devica.product.domain;

import static com.wrb.devica.fixture.CpuFixture.cpu;
import static com.wrb.devica.fixture.GpuFixture.gpu;
import static com.wrb.devica.fixture.LaptopFixture.laptop;
import static org.assertj.core.api.Assertions.assertThat;

import com.wrb.devica.category.domain.ProductCategory;
import com.wrb.devica.category.domain.ProductCategoryCode;
import com.wrb.devica.category.domain.ProductCategoryRepository;
import com.wrb.devica.common.JpaSliceTest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@JpaSliceTest
class LaptopRepositoryTest {

    @Autowired
    private ProductCategoryRepository productCategoryRepository;

    @Autowired
    private CpuRepository cpuRepository;

    @Autowired
    private GpuRepository gpuRepository;

    @Autowired
    private LaptopRepository laptopRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void CPU_와_함께_조회하면_CPU_까지_채워서_반환한다() {
        // given
        ProductCategory category = productCategoryRepository.save(ProductCategory.from(ProductCategoryCode.LAPTOP));
        Laptop laptop = laptopRepository.save(laptop().category(category)
            .cpu(cpuRepository.save(cpu().build()))
            .gpu(gpuRepository.save(gpu().build()))
            .build());
        entityManager.flush();
        entityManager.clear();

        // when
        Laptop found = laptopRepository.findWithCpuById(laptop.getId()).orElseThrow();

        // then
        assertThat(Hibernate.isInitialized(found.getCpu())).isTrue();
    }
}
