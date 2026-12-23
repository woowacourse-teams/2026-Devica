package com.wrb.devica.product.infrastructure.persistence;

import static com.wrb.devica.product.domain.QCpu.cpu;
import static com.wrb.devica.product.domain.QGpu.gpu;
import static com.wrb.devica.product.domain.QLaptop.laptop;
import static com.wrb.devica.product.domain.QProductMinPrice.productMinPrice;

import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import com.wrb.devica.product.application.LaptopQueryRepository;
import com.wrb.devica.product.application.dto.LaptopSearchCondition;
import com.wrb.devica.product.application.dto.ProductSummaryRow;
import com.wrb.devica.product.application.dto.QProductSummaryRow;
import com.wrb.devica.product.application.dto.SortType;
import com.wrb.devica.product.domain.ColorGamut;
import com.wrb.devica.product.domain.CpuTier;
import com.wrb.devica.product.domain.GpuTier;
import com.wrb.devica.product.domain.OfferStatus;
import com.wrb.devica.product.domain.Os;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.SliceImpl;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

@Repository
public class QuerydslLaptopQueryRepository implements LaptopQueryRepository {

    private final JPAQueryFactory queryFactory;

    public QuerydslLaptopQueryRepository(EntityManager entityManager) {
        this.queryFactory = new JPAQueryFactory(entityManager);
    }

    @Override
    public Slice<ProductSummaryRow> findSummariesWithMinPrice(
        LaptopSearchCondition condition, SortType sort, Pageable pageable) {
        int pageSize = pageable.getPageSize();
        List<ProductSummaryRow> found = findSortedPage(condition, sort, pageable.getOffset(), pageSize + 1);
        boolean hasNext = found.size() > pageSize;

        if (hasNext) {
            found = found.subList(0, pageSize);
        }

        return new SliceImpl<>(found, pageable, hasNext);
    }

    private List<ProductSummaryRow> findSortedPage(LaptopSearchCondition condition,
                                                   SortType sort, long offset, int limit) {
        if (isPriceSort(sort)) {
            return findSortedPageByPrice(condition, sort, offset, limit);
        }

        return selectSummary()
            .from(laptop)
            .join(laptop.cpu, cpu)
            .join(laptop.gpu, gpu)
            .leftJoin(productMinPrice).on(productMinPrice.productId.eq(laptop.id))
            .where(conditions(condition))
            .orderBy(orders(sort))
            .offset(offset)
            .limit(limit)
            .fetch();
    }

    private boolean isPriceSort(SortType sort) {
        return sort == SortType.PRICE_ASC || sort == SortType.PRICE_DESC;
    }

    private List<ProductSummaryRow> findSortedPageByPrice(LaptopSearchCondition condition,
                                                          SortType sort, long offset, int limit) {
        List<ProductSummaryRow> priced = findPriced(condition, sort, offset, limit);

        if (priced.size() == limit || hasPriceCondition(condition)) {
            return priced;
        }

        long unpricedOffset = 0;

        if (priced.isEmpty()) {
            unpricedOffset = offset - countPriced(condition);
        }

        List<ProductSummaryRow> found = new ArrayList<>(priced);
        found.addAll(findUnpriced(condition, unpricedOffset, limit - priced.size()));
        return found;
    }

    private List<ProductSummaryRow> findPriced(LaptopSearchCondition condition,
                                               SortType sort, long offset, int limit) {
        return selectSummary()
            .from(productMinPrice)
            .join(laptop).on(laptop.id.eq(productMinPrice.productId))
            .join(laptop.cpu, cpu)
            .join(laptop.gpu, gpu)
            .where(conditions(condition))
            .orderBy(orders(sort))
            .offset(offset)
            .limit(limit)
            .fetch();
    }

    private boolean hasPriceCondition(LaptopSearchCondition condition) {
        return condition.minPrice() != null || condition.maxPrice() != null;
    }

    private long countPriced(LaptopSearchCondition condition) {
        return queryFactory
            .select(productMinPrice.count())
            .from(productMinPrice)
            .join(laptop).on(laptop.id.eq(productMinPrice.productId))
            .join(laptop.cpu, cpu)
            .join(laptop.gpu, gpu)
            .where(conditions(condition))
            .fetchOne();
    }

    private List<ProductSummaryRow> findUnpriced(LaptopSearchCondition condition, long offset, int limit) {
        return selectSummary()
            .from(laptop)
            .join(laptop.cpu, cpu)
            .join(laptop.gpu, gpu)
            .leftJoin(productMinPrice).on(productMinPrice.productId.eq(laptop.id))
            .where(conditions(condition))
            .where(productMinPrice.productId.isNull())
            .orderBy(laptop.id.asc())
            .offset(offset)
            .limit(limit)
            .fetch();
    }

    private JPAQuery<ProductSummaryRow> selectSummary() {
        return queryFactory.select(new QProductSummaryRow(
            laptop.id,
            laptop.brand,
            laptop.name,
            laptop.imageKey,
            productMinPrice.minPrice,
            productMinPrice.status,
            laptop.os,
            cpu.name,
            cpu.score,
            gpu.name,
            gpu.score,
            laptop.memoryGb,
            laptop.storageGb,
            laptop.colorGamut
        ));
    }

    // 정렬 값이 같으면 id 순으로 둔다. 가격순은 인덱스를 읽는 방향을 따라야 정렬 없이 인덱스만으로 읽힌다
    private OrderSpecifier<?>[] orders(SortType sort) {
        if (sort == null) {
            return new OrderSpecifier[]{laptop.id.asc()};
        }

        return switch (sort) {
            case PRICE_ASC -> new OrderSpecifier[]{productMinPrice.minPrice.asc(), productMinPrice.productId.asc()};
            case PRICE_DESC -> new OrderSpecifier[]{productMinPrice.minPrice.desc(), productMinPrice.productId.desc()};
        };
    }

    // 추천 결과의 '살 수 있는 최저가'다. 판매 중인 곳이 없어 품절 전 마지막 가격을 보여주는 제품은 비교하지 않는다.
    @Override
    public Long findMinPrice(LaptopSearchCondition condition) {
        return queryFactory
            .select(productMinPrice.minPrice.min())
            .from(productMinPrice)
            .join(laptop).on(laptop.id.eq(productMinPrice.productId))
            .join(laptop.cpu, cpu)
            .join(laptop.gpu, gpu)
            .where(conditions(condition))
            .where(productMinPrice.status.eq(OfferStatus.ON_SALE))
            .fetchOne();
    }

    @Override
    public List<String> findBrands(Os os) {
        return queryFactory
            .select(laptop.brand)
            .distinct()
            .from(laptop)
            .where(osEq(os))
            .orderBy(laptop.brand.asc())
            .fetch();
    }

    private Predicate[] conditions(LaptopSearchCondition condition) {
        return new Predicate[]{
            osEq(condition.os()),
            cpuTierAtLeast(condition.cpuTier()),
            colorGamutAtLeast(condition.colorGamut()),
            gpuTierAtLeast(condition.gpuTier()),
            memoryGbGoe(condition.memoryGb()),
            storageGbGoe(condition.storageGb()),
            keywordContains(condition.keyword()),
            brandEq(condition.brand()),
            minPriceGoe(condition.minPrice()),
            minPriceLoe(condition.maxPrice())
        };
    }

    private BooleanExpression osEq(Os os) {
        if (os == null) {
            return null;
        }
        return laptop.os.eq(os);
    }

    private BooleanExpression cpuTierAtLeast(CpuTier cpuTier) {
        if (cpuTier == null) {
            return null;
        }
        return cpu.score.goe(cpuTier.getMinScore());
    }

    private BooleanExpression colorGamutAtLeast(ColorGamut colorGamut) {
        if (colorGamut == null || colorGamut == ColorGamut.STANDARD) {
            return null;
        }
        return laptop.colorGamut.in(colorGamut.andAbove());
    }

    private BooleanExpression gpuTierAtLeast(GpuTier gpuTier) {
        if (gpuTier == null || gpuTier.isLowest()) {
            return null;
        }
        return gpu.score.goe(gpuTier.getMinScore());
    }

    private BooleanExpression memoryGbGoe(Integer memoryGb) {
        if (memoryGb == null) {
            return null;
        }
        return laptop.memoryGb.goe(memoryGb);
    }

    private BooleanExpression storageGbGoe(Integer storageGb) {
        if (storageGb == null) {
            return null;
        }
        return laptop.storageGb.goe(storageGb);
    }

    private BooleanExpression keywordContains(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return null;
        }
        return laptop.brand.containsIgnoreCase(keyword)
            .or(laptop.name.containsIgnoreCase(keyword));
    }

    private BooleanExpression brandEq(String brand) {
        if (!StringUtils.hasText(brand)) {
            return null;
        }
        return laptop.brand.eq(brand);
    }

    private BooleanExpression minPriceGoe(Long minPrice) {
        if (minPrice == null) {
            return null;
        }
        return productMinPrice.minPrice.goe(minPrice);
    }

    private BooleanExpression minPriceLoe(Long maxPrice) {
        if (maxPrice == null) {
            return null;
        }
        return productMinPrice.minPrice.loe(maxPrice);
    }
}
