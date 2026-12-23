package com.wrb.devica.product.infrastructure.persistence;

import static com.wrb.devica.fixture.CpuFixture.cpu;
import static com.wrb.devica.fixture.GpuFixture.gpu;
import static com.wrb.devica.fixture.LaptopFixture.laptop;
import static com.wrb.devica.fixture.LaptopSearchConditionFixture.condition;
import static com.wrb.devica.fixture.ProductOfferFixture.offer;
import static com.wrb.devica.fixture.ProductOfferFixture.onSaleOffer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.wrb.devica.category.domain.ProductCategory;
import com.wrb.devica.category.domain.ProductCategoryCode;
import com.wrb.devica.category.domain.ProductCategoryRepository;
import com.wrb.devica.common.JpaSliceTest;
import com.wrb.devica.common.MinPriceRefresher;
import com.wrb.devica.fixture.LaptopFixture.LaptopBuilder;
import com.wrb.devica.product.application.LaptopQueryRepository;
import com.wrb.devica.product.application.dto.LaptopSearchCondition;
import com.wrb.devica.product.application.dto.ProductSummaryRow.MatchBasis;
import com.wrb.devica.product.application.dto.ProductSummaryRow;
import com.wrb.devica.product.application.dto.SortType;
import com.wrb.devica.product.domain.ColorGamut;
import com.wrb.devica.product.domain.Cpu;
import com.wrb.devica.product.domain.CpuRepository;
import com.wrb.devica.product.domain.CpuTier;
import com.wrb.devica.product.domain.Gpu;
import com.wrb.devica.product.domain.GpuRepository;
import com.wrb.devica.product.domain.GpuTier;
import com.wrb.devica.product.domain.Laptop;
import com.wrb.devica.product.domain.LaptopRepository;
import com.wrb.devica.product.domain.OfferStatus;
import com.wrb.devica.product.domain.Os;
import com.wrb.devica.product.domain.ProductOfferRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;

@JpaSliceTest
@Import({MinPriceRefresher.class, QuerydslLaptopQueryRepository.class})
class QuerydslLaptopQueryRepositoryTest {

    private static final long DEFAULT_PRICE = 1_000_000L;

    @Autowired
    private ProductCategoryRepository productCategoryRepository;

    @Autowired
    private CpuRepository cpuRepository;

    @Autowired
    private GpuRepository gpuRepository;

    @Autowired
    private ProductOfferRepository productOfferRepository;

    @Autowired
    private MinPriceRefresher minPriceRefresher;

    @PersistenceContext
    private EntityManager entityManager;

    private ProductCategory category;

    private Cpu cpu;

    private Gpu gpu;
    @Autowired
    private LaptopRepository laptopRepository;

    @Autowired
    private LaptopQueryRepository laptopQueryRepository;

    @BeforeEach
    void setUpCategory() {
        category = productCategoryRepository.save(ProductCategory.from(ProductCategoryCode.LAPTOP));
        cpu = saveCpu();
        gpu = saveGpu(GpuTier.XX50.getMinScore());
    }

    @Test
    void 조건이_없을_때_조회하면_전체를_id_오름차순으로_반환한다() {
        // given
        onSaleLaptop(laptop().name("A"));
        onSaleLaptop(laptop().name("B"));

        // when
        Slice<ProductSummaryRow> found = findLaptops(0, 10);

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("A", "B");
        assertThat(found.hasNext()).isFalse();
    }

    @Test
    void os를_지정할_때_조회하면_해당_os만_반환한다() {
        // given
        onSaleLaptop(laptop().name("윈도우").os(Os.WINDOWS));
        onSaleLaptop(laptop().name("맥").os(Os.MAC));

        // when
        Slice<ProductSummaryRow> found = findLaptops(condition().os(Os.MAC).build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("맥");
    }

    @Test
    void cpu_등급을_지정할_때_조회하면_그_등급의_최소_점수_이상만_반환한다() {
        // given
        int minScore = CpuTier.P_HS.getMinScore();
        onSaleLaptop(laptop().name("낮음"), saveCpu(minScore - 1), DEFAULT_PRICE);
        onSaleLaptop(laptop().name("중간"), saveCpu(minScore), DEFAULT_PRICE);
        onSaleLaptop(laptop().name("높음"), saveCpu(minScore + 1), DEFAULT_PRICE);

        // when
        Slice<ProductSummaryRow> found = findLaptops(condition().cpuTier(CpuTier.P_HS).build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("중간", "높음");
    }

    @Test
    void GPU_등급을_지정할_때_조회하면_그_등급의_최소_점수_이상만_반환한다() {
        // given
        int minScore = GpuTier.XX60.getMinScore();
        onSaleLaptop(laptop().name("낮음"), cpu, saveGpu(minScore - 1), DEFAULT_PRICE);
        onSaleLaptop(laptop().name("같음"), cpu, saveGpu(minScore), DEFAULT_PRICE);
        onSaleLaptop(laptop().name("높음"), cpu, saveGpu(minScore + 1), DEFAULT_PRICE);

        // when
        Slice<ProductSummaryRow> found = findLaptops(condition().gpuTier(GpuTier.XX60).build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("같음", "높음");
    }

    @Test
    void 가장_낮은_화면_색_영역과_GPU_등급은_조건으로_보지_않는다() {
        // given
        int lowestMinScore = GpuTier.INTEGRATED.getMinScore();
        onSaleLaptop(laptop().name("넓음").colorGamut(ColorGamut.WIDE), cpu, saveGpu(lowestMinScore), DEFAULT_PRICE);
        onSaleLaptop(laptop().name("모름"), cpu, saveGpu(lowestMinScore - 1), DEFAULT_PRICE);

        // when
        Slice<ProductSummaryRow> found = findLaptops(
            condition().colorGamut(ColorGamut.STANDARD).gpuTier(GpuTier.INTEGRATED).build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("넓음", "모름");
    }

    @Test
    void 조회하면_사양_일치_판정에_쓸_값을_함께_담는다() {
        // given
        onSaleLaptop(laptop().memoryGb(32).storageGb(1024).colorGamut(ColorGamut.WIDE),
            saveCpu(21000), saveGpu(6500), DEFAULT_PRICE);

        // when
        Slice<ProductSummaryRow> found = findLaptops(condition().build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::matchBasis)
            .containsExactly(new MatchBasis(21000, 6500, 32, 1024, ColorGamut.WIDE));
    }

    @Test
    void 화면_색_영역을_지정할_때_조회하면_그_색_영역_이상만_반환한다() {
        // given
        onSaleLaptop(laptop().name("표준").colorGamut(ColorGamut.STANDARD));
        onSaleLaptop(laptop().name("넓음").colorGamut(ColorGamut.WIDE));
        onSaleLaptop(laptop().name("모름"));

        // when
        Slice<ProductSummaryRow> found = findLaptops(condition().colorGamut(ColorGamut.WIDE).build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("넓음");
    }

    @ParameterizedTest
    @ValueSource(strings = {"gram", "GRAM", "프로", "LG", "lg"})
    void 검색어가_브랜드나_제품명에_포함되면_조회한다(String keyword) {
        // given
        onSaleLaptop(laptop().brand("LG").name("gram 프로 16"));
        onSaleLaptop(laptop().brand("Apple").name("MacBook Air").os(Os.MAC));

        // when
        Slice<ProductSummaryRow> found = findLaptops(condition().keyword(keyword).build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("gram 프로 16");
    }

    @Test
    void 검색어가_공백뿐일_때_조회하면_조건으로_보지_않는다() {
        // given
        onSaleLaptop(laptop().name("A"));
        onSaleLaptop(laptop().name("B"));

        // when
        Slice<ProductSummaryRow> found = findLaptops(condition().keyword("   ").build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("A", "B");
    }

    @Test
    void 브랜드를_지정할_때_조회하면_완전히_일치하는_것만_반환한다() {
        // given
        onSaleLaptop(laptop().brand("LG").name("그램"));
        onSaleLaptop(laptop().brand("LG전자").name("그램2"));

        // when
        Slice<ProductSummaryRow> found = findLaptops(condition().brand("LG").build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("그램");
    }

    @Test
    void 최소_가격을_지정할_때_조회하면_최저가가_그_이상인_것만_반환한다() {
        // given
        onSaleLaptop(laptop().name("싼것"), 1_000_000L);
        onSaleLaptop(laptop().name("같은것"), 2_000_000L);
        onSaleLaptop(laptop().name("비싼것"), 3_000_000L);

        // when
        Slice<ProductSummaryRow> found = findLaptops(
            condition().minPrice(2_000_000L).build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name)
            .containsExactly("같은것", "비싼것");
    }

    @Test
    void 최대_가격을_지정할_때_조회하면_최저가가_그_이하인_것만_반환한다() {
        // given
        onSaleLaptop(laptop().name("싼것"), 1_000_000L);
        onSaleLaptop(laptop().name("같은것"), 2_000_000L);
        onSaleLaptop(laptop().name("비싼것"), 3_000_000L);

        // when
        Slice<ProductSummaryRow> found = findLaptops(
            condition().maxPrice(2_000_000L).build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name)
            .containsExactly("싼것", "같은것");
    }

    @Test
    void 가격_범위를_지정할_때_조회하면_그_사이만_반환한다() {
        // given
        onSaleLaptop(laptop().name("아래"), 1_000_000L);
        onSaleLaptop(laptop().name("안"), 2_000_000L);
        onSaleLaptop(laptop().name("위"), 3_000_000L);

        // when
        Slice<ProductSummaryRow> found = findLaptops(
            condition().minPrice(1_500_000L).maxPrice(2_500_000L).build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("안");
    }

    @Test
    void 조건을_여러_개_지정할_때_조회하면_모두_만족하는_것만_반환한다() {
        // given
        int enough = CpuTier.BASIC.getMinScore();
        onSaleLaptop(laptop().brand("LG").name("그램 16").os(Os.MAC), saveCpu(enough), DEFAULT_PRICE);
        onSaleLaptop(laptop().brand("LG").name("그램 저사양").os(Os.MAC), saveCpu(5000), DEFAULT_PRICE);
        onSaleLaptop(laptop().brand("LG").name("울트라 PC").os(Os.MAC), saveCpu(enough), DEFAULT_PRICE);
        onSaleLaptop(laptop().brand("Apple").name("그램과 비슷한 것").os(Os.MAC), saveCpu(enough), DEFAULT_PRICE);
        onSaleLaptop(laptop().brand("LG").name("그램 윈도우"), saveCpu(enough), DEFAULT_PRICE);

        // when
        Slice<ProductSummaryRow> found = findLaptops(condition().os(Os.MAC).cpuTier(CpuTier.BASIC)
            .memoryGb(16).storageGb(512).keyword("그램").brand("LG").build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("그램 16");
    }

    @Test
    void 페이지를_넘겨_조회하면_이어지는_결과와_hasNext를_반환한다() {
        // given
        onSaleLaptop(laptop().name("1"));
        onSaleLaptop(laptop().name("2"));
        onSaleLaptop(laptop().name("3"));

        // when
        Slice<ProductSummaryRow> firstPage = findLaptops(0, 2);
        Slice<ProductSummaryRow> lastPage = findLaptops(1, 2);

        // then
        assertThat(firstPage.getContent()).extracting(ProductSummaryRow::name).containsExactly("1", "2");
        assertThat(firstPage.hasNext()).isTrue();
        assertThat(lastPage.getContent()).extracting(ProductSummaryRow::name).containsExactly("3");
        assertThat(lastPage.hasNext()).isFalse();
    }

    @Test
    void 조건에_맞는_것이_없을_때_조회하면_빈_결과를_반환한다() {
        // given
        onSaleLaptop(laptop().name("유일"));

        // when
        Slice<ProductSummaryRow> found = findLaptops(condition().os(Os.MAC).build());

        // then
        assertThat(found.getContent()).isEmpty();
        assertThat(found.hasNext()).isFalse();
    }

    @Test
    void 페이지가_범위를_넘을_때_조회하면_빈_결과를_반환한다() {
        // given
        onSaleLaptop(laptop().name("1"));
        onSaleLaptop(laptop().name("2"));

        // when
        Slice<ProductSummaryRow> found = findLaptops(5, 10);

        // then
        assertThat(found.getContent()).isEmpty();
        assertThat(found.hasNext()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(SortType.class)
    void 일시품절_판매처만_있는_제품도_모든_정렬에서_마지막_확인_가격과_함께_노출한다(SortType sort) {
        // given
        Laptop temporarilySoldOut = laptopOf(laptop().name("일시품절").brand("일시품절브랜드"));
        productOfferRepository.save(offer().product(temporarilySoldOut).price(1_200_000L)
            .status(OfferStatus.TEMPORARILY_SOLD_OUT).build());
        minPriceRefresher.refresh(temporarilySoldOut.getId());
        laptopOf(laptop().name("오퍼없음").brand("오퍼없는브랜드"));
        entityManager.flush();
        entityManager.clear();

        // when
        var found = laptopQueryRepository.findSummariesWithMinPrice(condition().build(), sort, PageRequest.of(0, 10));

        // then
        assertThat(found.getContent())
            .extracting(ProductSummaryRow::name, ProductSummaryRow::minPrice)
            .containsExactlyInAnyOrder(tuple("일시품절", 1_200_000L), tuple("오퍼없음", null));
        assertThat(laptopQueryRepository.findBrands(null)).containsExactly("오퍼없는브랜드", "일시품절브랜드");
    }

    @Test
    void 판매_중인_판매처가_없으면_품절_전_마지막_가격_중_최저가를_그_판매처_상태와_함께_둔다() {
        // given
        onSaleLaptop(laptop().name("판매중"));
        laptopOf(laptop().name("오퍼없음"));
        Laptop temporarilySoldOut = laptopOf(laptop().name("일시품절"));
        productOfferRepository.save(offer().product(temporarilySoldOut).price(1_500_000L)
            .status(OfferStatus.TEMPORARILY_SOLD_OUT).build());
        productOfferRepository.save(
            offer().product(temporarilySoldOut).price(1_000_000L).status(OfferStatus.DISCONTINUED).build());
        minPriceRefresher.refresh(temporarilySoldOut.getId());
        Laptop soldOut = laptopOf(laptop().name("품절"));
        productOfferRepository.save(offer().product(soldOut).price(900_000L).status(OfferStatus.SOLD_OUT).build());
        minPriceRefresher.refresh(soldOut.getId());
        Laptop tied = laptopOf(laptop().name("같은가격"));
        productOfferRepository.save(offer().product(tied).price(800_000L).status(OfferStatus.SOLD_OUT).build());
        productOfferRepository.save(offer().product(tied).price(800_000L)
            .status(OfferStatus.TEMPORARILY_SOLD_OUT).build());
        minPriceRefresher.refresh(tied.getId());
        Laptop mixed = laptopOf(laptop().name("판매중우선"));
        productOfferRepository.save(offer().product(mixed).price(2_000_000L).status(OfferStatus.ON_SALE).build());
        productOfferRepository.save(offer().product(mixed).price(700_000L).status(OfferStatus.SOLD_OUT).build());
        productOfferRepository.save(offer().product(mixed).price(600_000L)
            .status(OfferStatus.TEMPORARILY_SOLD_OUT).build());
        minPriceRefresher.refresh(mixed.getId());

        // when
        Slice<ProductSummaryRow> found = findLaptops(0, 10);

        // then
        assertThat(found.getContent())
            .extracting(ProductSummaryRow::name, ProductSummaryRow::minPrice, ProductSummaryRow::priceStatus)
            .containsExactly(
                tuple("판매중", DEFAULT_PRICE, OfferStatus.ON_SALE),
                tuple("오퍼없음", null, null),
                tuple("일시품절", 1_000_000L, OfferStatus.DISCONTINUED),
                tuple("품절", 900_000L, OfferStatus.SOLD_OUT),
                tuple("같은가격", 800_000L, OfferStatus.TEMPORARILY_SOLD_OUT),
                tuple("판매중우선", 2_000_000L, OfferStatus.ON_SALE)
            );
    }

    @Test
    void 가격_조건을_지정할_때_조회하면_최저가가_없는_노트북은_제외한다() {
        // given
        onSaleLaptop(laptop().name("판매중"), 1_000_000L);
        laptopOf(laptop().name("오퍼없음"));

        // when
        Slice<ProductSummaryRow> found = findLaptops(
            condition().minPrice(0L).build());

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("판매중");
    }

    @Test
    void 가격_낮은_순으로_조회하면_최저가_오름차순으로_반환한다() {
        // given
        onSaleLaptop(laptop().name("비쌈"), 3_000_000L);
        onSaleLaptop(laptop().name("쌈"), 1_000_000L);
        onSaleLaptop(laptop().name("중간"), 2_000_000L);

        // when
        Slice<ProductSummaryRow> found = findLaptops(SortType.PRICE_ASC);

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("쌈", "중간", "비쌈");
    }

    @Test
    void 가격_높은_순으로_조회하면_최저가_내림차순으로_반환한다() {
        // given
        onSaleLaptop(laptop().name("쌈"), 1_000_000L);
        onSaleLaptop(laptop().name("비쌈"), 3_000_000L);
        onSaleLaptop(laptop().name("중간"), 2_000_000L);

        // when
        Slice<ProductSummaryRow> found = findLaptops(SortType.PRICE_DESC);

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("비쌈", "중간", "쌈");
    }

    @Test
    void 가격_낮은_순으로_조회할_때_최저가가_같으면_id_오름차순으로_반환한다() {
        // given
        onSaleLaptop(laptop().name("먼저"), 1_000_000L);
        onSaleLaptop(laptop().name("나중"), 1_000_000L);

        // when
        Slice<ProductSummaryRow> found = findLaptops(SortType.PRICE_ASC);

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("먼저", "나중");
    }

    // 최저가 인덱스를 거꾸로 읽기 때문에 같은 가격 안에서도 id 를 거꾸로 읽는다
    @Test
    void 가격_높은_순으로_조회할_때_최저가가_같으면_id_내림차순으로_반환한다() {
        // given
        onSaleLaptop(laptop().name("먼저"), 1_000_000L);
        onSaleLaptop(laptop().name("나중"), 1_000_000L);

        // when
        Slice<ProductSummaryRow> found = findLaptops(SortType.PRICE_DESC);

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("나중", "먼저");
    }

    @ParameterizedTest
    @EnumSource(value = SortType.class, names = {"PRICE_ASC", "PRICE_DESC"})
    void 가격순으로_페이지를_넘기면_최저가가_있는_노트북_뒤에_없는_노트북이_이어진다(SortType sort) {
        // given
        onSaleLaptop(laptop().name("판매중1"), 1_000_000L);
        onSaleLaptop(laptop().name("판매중2"), 1_000_000L);
        onSaleLaptop(laptop().name("판매중3"), 1_000_000L);
        laptopOf(laptop().name("오퍼없음1"));
        laptopOf(laptop().name("오퍼없음2"));

        // when
        Slice<ProductSummaryRow> first = findLaptops(condition().build(), sort, 0, 2);
        Slice<ProductSummaryRow> boundary = findLaptops(condition().build(), sort, 1, 2);
        Slice<ProductSummaryRow> last = findLaptops(condition().build(), sort, 2, 2);

        // then
        assertThat(first.getContent()).extracting(ProductSummaryRow::minPrice).doesNotContainNull();
        assertThat(first.hasNext()).isTrue();
        assertThat(boundary.getContent()).extracting(ProductSummaryRow::name).last().isEqualTo("오퍼없음1");
        assertThat(boundary.hasNext()).isTrue();
        assertThat(last.getContent()).extracting(ProductSummaryRow::name).containsExactly("오퍼없음2");
        assertThat(last.hasNext()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = SortType.class, names = {"PRICE_ASC", "PRICE_DESC"})
    void 가격순으로_지정하면_최저가가_없는_노트북은_맨_뒤에_둔다(SortType sort) {
        // given
        laptopOf(laptop().name("오퍼없음"));
        onSaleLaptop(laptop().name("판매중"), 1_000_000L);

        // when
        Slice<ProductSummaryRow> found = findLaptops(sort);

        // then
        assertThat(found.getContent()).extracting(ProductSummaryRow::name).containsExactly("판매중", "오퍼없음");
    }

    @Test
    void 최저가를_조회하면_조건에_맞는_노트북_중_가장_낮은_최저가를_반환한다() {
        // given
        int minScore = CpuTier.P_HS.getMinScore();
        onSaleLaptop(laptop().name("등급_미달"), saveCpu(minScore - 1), 500_000L);
        onSaleLaptop(laptop().name("메모리_미달").memoryGb(8), saveCpu(minScore), 600_000L);
        onSaleLaptop(laptop().name("상위_사양").memoryGb(32), saveCpu(minScore + 1), 1_200_000L);
        onSaleLaptop(laptop().name("맞음"), saveCpu(minScore), 1_500_000L);
        laptopOf(laptop().name("오퍼없음"));

        // when
        Long minPrice = findMinPrice(condition().cpuTier(CpuTier.P_HS).memoryGb(16).build());

        // then
        assertThat(minPrice).isEqualTo(1_200_000L);
    }

    @Test
    void GPU_등급을_지정해_최저가를_조회하면_그_등급_이상_노트북의_최저가를_반환한다() {
        // given
        int minScore = GpuTier.XX60.getMinScore();
        onSaleLaptop(laptop().name("등급_미달"), cpu, saveGpu(minScore - 1), 500_000L);
        onSaleLaptop(laptop().name("맞음"), cpu, saveGpu(minScore), 1_500_000L);

        // when
        Long minPrice = findMinPrice(condition().gpuTier(GpuTier.XX60).build());

        // then
        assertThat(minPrice).isEqualTo(1_500_000L);
    }

    @Test
    void 조건에_맞는_판매_중인_노트북이_없을_때_최저가를_조회하면_null을_반환한다() {
        // given
        onSaleLaptop(laptop().name("윈도우").os(Os.WINDOWS));
        laptopOf(laptop().name("오퍼없는_맥").os(Os.MAC));

        // when
        Long minPrice = findMinPrice(condition().os(Os.MAC).build());

        // then
        assertThat(minPrice).isNull();
    }

    @Test
    void 브랜드를_조회하면_겹치지_않게_이름순으로_반환한다() {
        // given
        laptopOf(laptop().brand("Samsung"));
        laptopOf(laptop().brand("LG"));
        laptopOf(laptop().brand("LG"));

        // when
        List<String> brands = laptopQueryRepository.findBrands(null);

        // then
        assertThat(brands).containsExactly("LG", "Samsung");
    }

    @Test
    void 브랜드를_조회하면_대소문자를_구분하지_않고_이름순으로_반환한다() {
        // given
        laptopOf(laptop().brand("ASUS"));
        laptopOf(laptop().brand("Acer"));

        // when
        List<String> brands = laptopQueryRepository.findBrands(null);

        // then
        // 대소문자를 가리면 "ASUS" 가 "Acer" 보다 앞선다
        assertThat(brands).containsExactly("Acer", "ASUS");
    }

    @Test
    void os를_지정해_브랜드를_조회하면_그_os의_브랜드만_반환한다() {
        // given
        laptopOf(laptop().brand("Apple").os(Os.MAC));
        laptopOf(laptop().brand("LG").os(Os.WINDOWS));

        // when
        List<String> brands = laptopQueryRepository.findBrands(Os.MAC);

        // then
        assertThat(brands).containsExactly("Apple");
    }

    private Laptop onSaleLaptop(LaptopBuilder builder) {
        return onSaleLaptop(builder, DEFAULT_PRICE);
    }

    private Laptop onSaleLaptop(LaptopBuilder builder, long price) {
        return onSaleLaptop(builder, cpu, price);
    }

    private Laptop onSaleLaptop(LaptopBuilder builder, Cpu cpu, long price) {
        return onSaleLaptop(builder, cpu, gpu, price);
    }

    private Laptop onSaleLaptop(LaptopBuilder builder, Cpu cpu, Gpu gpu, long price) {
        Laptop laptop = laptopRepository.save(builder.category(category).cpu(cpu).gpu(gpu).build());
        productOfferRepository.save(onSaleOffer(laptop, price));
        minPriceRefresher.refresh(laptop.getId());
        return laptop;
    }

    private Laptop laptopOf(LaptopBuilder builder) {
        return laptopRepository.save(builder.category(category).cpu(cpu).gpu(gpu).build());
    }

    private Cpu saveCpu() {
        return cpuRepository.save(cpu().build());
    }

    private Cpu saveCpu(int score) {
        return cpuRepository.save(cpu().score(score).build());
    }

    private Gpu saveGpu(int score) {
        return gpuRepository.save(gpu().score(score).build());
    }

    private Slice<ProductSummaryRow> findLaptops(LaptopSearchCondition condition) {
        return findLaptops(condition, 0, 10);
    }

    private Slice<ProductSummaryRow> findLaptops(int page, int size) {
        return findLaptops(condition().build(), page, size);
    }

    private Slice<ProductSummaryRow> findLaptops(SortType sort) {
        return findLaptops(condition().build(), sort, 0, 10);
    }

    private Slice<ProductSummaryRow> findLaptops(LaptopSearchCondition condition, int page, int size) {
        return findLaptops(condition, null, page, size);
    }

    private Long findMinPrice(LaptopSearchCondition condition) {
        entityManager.flush();
        entityManager.clear();
        return laptopQueryRepository.findMinPrice(condition);
    }

    private Slice<ProductSummaryRow> findLaptops(LaptopSearchCondition condition, SortType sort,
                                                      int page, int size) {
        entityManager.flush();
        entityManager.clear();
        return laptopQueryRepository.findSummariesWithMinPrice(condition, sort, PageRequest.of(page, size));
    }
}
