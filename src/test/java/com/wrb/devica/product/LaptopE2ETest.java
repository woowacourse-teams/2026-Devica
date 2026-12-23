package com.wrb.devica.product;

import static com.wrb.devica.fixture.CpuFixture.cpu;
import static com.wrb.devica.fixture.GpuFixture.gpu;
import static com.wrb.devica.fixture.LaptopFixture.laptop;
import static com.wrb.devica.fixture.ProductOfferFixture.offer;
import static com.wrb.devica.fixture.ProductOfferFixture.onSaleOffer;
import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.wrb.devica.category.domain.ProductCategory;
import com.wrb.devica.category.domain.ProductCategoryCode;
import com.wrb.devica.category.domain.ProductCategoryRepository;
import com.wrb.devica.common.E2ETest;
import com.wrb.devica.common.MinPriceRefresher;
import com.wrb.devica.fixture.LaptopFixture.LaptopBuilder;
import com.wrb.devica.product.application.ProductOfferService;
import com.wrb.devica.product.application.dto.PriceRefreshTarget;
import com.wrb.devica.product.domain.Cpu;
import com.wrb.devica.product.domain.CpuRepository;
import com.wrb.devica.product.domain.CpuTier;
import com.wrb.devica.product.domain.Gpu;
import com.wrb.devica.product.domain.GpuRepository;
import com.wrb.devica.product.domain.Laptop;
import com.wrb.devica.product.domain.LaptopRepository;
import com.wrb.devica.product.domain.OfferStatus;
import com.wrb.devica.product.domain.Os;
import com.wrb.devica.product.domain.Product;
import com.wrb.devica.product.domain.ProductOffer;
import com.wrb.devica.product.domain.ProductOfferRepository;
import com.wrb.devica.product.domain.Seller;
import com.wrb.devica.product.infrastructure.coupang.CoupangPriceRefreshJob;
import com.wrb.devica.product.infrastructure.coupang.CoupangProductSearchClient;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@Import(MinPriceRefresher.class)
class LaptopE2ETest extends E2ETest {

    private static final String PATH = "/api/product-categories/LAPTOP/products";

    @Autowired
    private ProductCategoryRepository productCategoryRepository;

    @Autowired
    private CpuRepository cpuRepository;

    @Autowired
    private GpuRepository gpuRepository;

    @Autowired
    private LaptopRepository laptopRepository;

    @Autowired
    private ProductOfferRepository productOfferRepository;

    @Autowired
    private MinPriceRefresher minPriceRefresher;

    @Autowired
    private ProductOfferService productOfferService;

    private ProductCategory category;

    private Cpu cpu;

    private Gpu gpu;

    @BeforeEach
    void setUpCategory() {
        category = productCategoryRepository.save(ProductCategory.from(ProductCategoryCode.LAPTOP));
        cpu = saveCpu();
        gpu = gpuRepository.save(gpu().build());
    }

    // UC-07: 전체 제품을 조회한다
    @Test
    void 노트북_목록을_조회하면_사양과_최저가를_함께_받는다() {
        // given
        Laptop saved = laptopRepository.save(laptop().category(category)
            .gpu(gpuRepository.save(gpu().name("Intel Arc 140V").build()))
            .brand("LG")
            .name("gram Pro 16")
            .cpu(cpuRepository.save(cpu().name("Intel Core Ultra 7 255H").coreCount(16).score(20000).build()))
            .memoryGb(32)
            .storageGb(1024)
            .build());

        addOnSaleOffer(saved, 2_990_000L);
        addOnSaleOffer(saved, 2_850_000L);

        // when & then
        given()
            .when().get(PATH)
            .then().statusCode(200)
            .body("content.size()", is(1))
            .body("content[0].name", is("gram Pro 16"))
            .body("content[0].specs.code", contains("OS", "CPU", "GPU", "MEMORY", "STORAGE", "COLOR_GAMUT"))
            .body("content[0].specs.displayValue",
                contains("Windows", "Intel Core Ultra 7 255H", "Intel Arc 140V", "32GB", "1TB", "표준 색 영역(sRGB)"))
            .body("content[0].specMatch", nullValue())
            .body("content[0].minPrice", is(2_850_000));
    }

    @Test
    void 사양_조건으로_목록을_조회하면_조건보다_높은_항목을_함께_받는다() {
        // given
        laptopRepository.save(laptop().category(category).cpu(cpu).gpu(gpu).memoryGb(32).storageGb(512).build());

        // when & then
        given()
            .queryParam("memoryGb", 16)
            .queryParam("storageGb", 512)
            .when().get(PATH)
            .then().statusCode(200)
            .body("content[0].specMatch.status", is("EXCEEDED"))
            .body("content[0].specMatch.exceededSpecs", contains("MEMORY"));
    }

    @Test
    void 목록과_상세에서_이미지_주소만_반환한다() {
        Laptop saved = laptopRepository.save(laptop().category(category).gpu(gpu).cpu(cpu)
            .imageKey("/devica/products/sample.webp").build());

        String imageUrl = "https://images.example.test/devica/products/sample.webp";

        given()
            .when().get(PATH)
            .then().statusCode(200)
            .body("content[0].imageUrl", is(imageUrl))
            .body("content[0].containsKey('imageKey')", is(false));

        given()
            .when().get("/api/products/" + saved.getId())
            .then().statusCode(200)
            .body("imageUrl", is(imageUrl))
            .body("containsKey('imageKey')", is(false));
    }

    // UC-07/UC-08: 검색어와 가격·사양·OS·브랜드 조건을 적용할 수 있고, 조건을 지정하면 조건을 만족하는 제품만 반환한다
    @Test
    void 조건을_지정하면_전부_만족하는_노트북만_받는다() {
        onSaleLaptop(laptop().brand("LG").name("대상 프로"), 2_500_000L);

        // 조건을 하나씩만 어긋나게 둔다
        onSaleLaptop(laptop().brand("LG").name("os 프로").os(Os.MAC), 2_500_000L);
        addOnSaleOffer(laptopRepository.save(laptop().category(category).gpu(gpu).cpu(cpu).brand("LG").name("cpu 프로")
            .cpu(cpuRepository.save(cpu().score(5000).build())).build()), 2_500_000L);
        onSaleLaptop(laptop().brand("LG").name("메모리 프로").memoryGb(8), 2_500_000L);
        onSaleLaptop(laptop().brand("LG").name("저장장치 프로").storageGb(256), 2_500_000L);
        onSaleLaptop(laptop().brand("LG").name("싼 프로"), 900_000L);
        onSaleLaptop(laptop().brand("LG").name("비싼 프로"), 5_000_000L);
        onSaleLaptop(laptop().brand("Apple").name("브랜드 프로"), 2_500_000L);
        onSaleLaptop(laptop().brand("LG").name("검색어 불일치"), 2_500_000L);

        // when & then
        given()
            .queryParam("keyword", "프로")
            .queryParam("brand", "LG")
            .queryParam("os", "WINDOWS")
            .queryParam("cpuTier", CpuTier.H)
            .queryParam("memoryGb", 16)
            .queryParam("storageGb", 512)
            .queryParam("minPrice", 1_000_000L)
            .queryParam("maxPrice", 3_000_000L)
            .when().get(PATH)
            .then().statusCode(200)
            .body("content.size()", is(1))
            .body("content[0].name", is("대상 프로"));
    }

    // UC-07: 목록을 나눠 받고 다음 페이지가 있는지 안다
    @Test
    void 페이지를_넘기면_이어지는_노트북과_다음_페이지_여부를_받는다() {
        // given
        onSaleLaptop(laptop().name("첫째"), 1_000_000L);
        onSaleLaptop(laptop().name("둘째"), 1_000_000L);
        onSaleLaptop(laptop().name("셋째"), 1_000_000L);

        // when & then
        given()
            .queryParam("size", 2)
            .when().get(PATH)
            .then().statusCode(200)
            .body("content.name", contains("첫째", "둘째"))
            .body("hasNext", is(true));

        given()
            .queryParam("page", 1)
            .queryParam("size", 2)
            .when().get(PATH)
            .then().statusCode(200)
            .body("content.name", contains("셋째"))
            .body("hasNext", is(false));
    }

    // UC-08: 검색 조건을 초기화한다
    @Test
    void 조건을_빼면_다시_전체를_받는다() {
        // given
        onSaleLaptop(laptop().brand("LG").name("그램"), 2_850_000L);
        onSaleLaptop(laptop().brand("Apple").name("맥북"), 1_890_000L);

        // when & then
        given()
            .queryParam("brand", "LG")
            .when().get(PATH)
            .then().statusCode(200)
            .body("content.size()", is(1));

        given()
            .when().get(PATH)
            .then().statusCode(200)
            .body("content.size()", is(2));
    }

    // UC-07: 결과가 없어도 조회는 성공한 것이다
    @Test
    void 조건에_맞는_노트북이_없으면_빈_목록을_받는다() {
        // given
        onSaleLaptop(laptop().name("그램"), 2_850_000L);

        // when & then
        given()
            .queryParam("minPrice", 9_000_000L)
            .when().get(PATH)
            .then().statusCode(200)
            .body("content.size()", is(0))
            .body("hasNext", is(false));
    }

    // UC-09: 가격 낮은 순·가격 높은 순으로 정렬한다. 검색 조건을 유지한 채 정렬된 목록을 표시한다.
    @Test
    void 정렬_기준을_고르면_조건을_유지한_채_그_순서대로_받는다() {
        // given
        onSaleLaptop(laptop().brand("LG").name("비쌈").memoryGb(32).storageGb(1024), saveCpu(40_000), 3_000_000L);
        onSaleLaptop(laptop().brand("LG").name("쌈"), 1_000_000L);
        onSaleLaptop(laptop().brand("LG").name("중간"), 2_000_000L);
        onSaleLaptop(laptop().brand("Apple").name("브랜드 불일치"), 500_000L);

        // when & then
        given()
            .queryParam("brand", "LG")
            .queryParam("sort", "PRICE_ASC")
            .when().get(PATH)
            .then().statusCode(200)
            .body("content.name", contains("쌈", "중간", "비쌈"));

        given()
            .queryParam("brand", "LG")
            .queryParam("sort", "PRICE_DESC")
            .when().get(PATH)
            .then().statusCode(200)
            .body("content.name", contains("비쌈", "중간", "쌈"));
    }

    // UC-09: 정렬 기준을 고르지 않으면 가격 낮은 순으로 정렬한다
    @Test
    void 정렬_기준을_고르지_않으면_가격_낮은_순으로_받는다() {
        // given
        onSaleLaptop(laptop().name("비쌈"), 3_000_000L);
        onSaleLaptop(laptop().name("쌈"), 1_000_000L);

        // when & then
        given()
            .when().get(PATH)
            .then().statusCode(200)
            .body("content.name", contains("쌈", "비쌈"));
    }

    @Test
    void 최저가를_조회하면_같은_조건의_가격_낮은_순_목록_첫_노트북_가격을_받는다() {
        // given
        onSaleLaptop(laptop().name("맥").os(Os.MAC), 900_000L);
        onSaleLaptop(laptop().name("메모리_미달").memoryGb(8), 1_000_000L);
        onSaleLaptop(laptop().name("상위_사양").memoryGb(32), 1_500_000L);
        onSaleLaptop(laptop().name("맞음"), 2_000_000L);

        // when & then
        given()
            .queryParam("os", "WINDOWS")
            .queryParam("memoryGb", 16)
            .when().get(PATH + "/min-price")
            .then().statusCode(200)
            .body("minPrice", is(1_500_000));

        given()
            .queryParam("os", "WINDOWS")
            .queryParam("memoryGb", 16)
            .queryParam("sort", "PRICE_ASC")
            .when().get(PATH)
            .then().statusCode(200)
            .body("content[0].minPrice", is(1_500_000));
    }

    @Test
    void 조건에_맞는_판매_중인_노트북이_없으면_최저가로_null을_받는다() {
        // given
        laptopOf(laptop().name("오퍼없음"));

        // when & then
        given()
            .when().get(PATH + "/min-price")
            .then().statusCode(200)
            .body("containsKey('minPrice')", is(true))
            .body("minPrice", nullValue());
    }

    @Test
    void 살_수_있는_최저가는_판매_중인_곳이_없어_품절_전_가격을_보여주는_노트북을_비교하지_않는다() {
        // given
        Laptop soldOut = laptopOf(laptop().name("품절"));
        productOfferRepository.save(offer().product(soldOut).price(900_000L).status(OfferStatus.SOLD_OUT).build());
        minPriceRefresher.refresh(soldOut.getId());
        Laptop temporarilySoldOut = laptopOf(laptop().name("일시품절"));
        productOfferRepository.save(offer().product(temporarilySoldOut).price(1_000_000L)
            .status(OfferStatus.TEMPORARILY_SOLD_OUT).build());
        minPriceRefresher.refresh(temporarilySoldOut.getId());
        onSaleLaptop(laptop().name("판매중"), 1_500_000L);

        // when & then
        given()
            .when().get(PATH + "/min-price")
            .then().statusCode(200)
            .body("minPrice", is(1_500_000));
        given()
            .queryParam("sort", "PRICE_ASC")
            .when().get(PATH)
            .then().statusCode(200)
            .body("content.name", contains("품절", "일시품절", "판매중"))
            .body("content.priceStatus", contains("SOLD_OUT", "TEMPORARILY_SOLD_OUT", "ON_SALE"));
    }

    // UC-07: 판매처가 없는 제품도 목록에 넣고 가격은 비워둔다. 일시품절이면 마지막 확인 가격을 최저가로 보여준다
    @Test
    void 판매처가_없는_노트북도_목록에_나오고_일시품절_노트북은_마지막_확인_가격을_보여준다() {
        // given
        onSaleLaptop(laptop().name("판매중"));

        laptopOf(laptop().name("오퍼없음"));

        Laptop temporarilySoldOut = laptopOf(laptop().name("일시품절"));
        productOfferRepository.save(offer().product(temporarilySoldOut).price(1_500_000L)
            .status(OfferStatus.TEMPORARILY_SOLD_OUT).build());
        minPriceRefresher.refresh(temporarilySoldOut.getId());

        // when & then
        given()
            .when().get(PATH)
            .then().statusCode(200)
            .body("content.name", contains("판매중", "일시품절", "오퍼없음"))
            .body("content.minPrice", contains(1_000_000, 1_500_000, null));
    }

    @Test
    void 상위_검색_후보에_없어도_기존_가격과_확인일과_목록_상세_노출을_유지한다() {
        // given
        Laptop laptop = laptopOf(laptop().name("검색에서빠진상품"));
        ProductOffer offer = productOfferRepository.save(ProductOffer.builder().productId(laptop.getId()).seller(Seller.COUPANG).name("쿠팡")
            .externalItemId("56").price(1_000_000L).checkedAt(LocalDate.of(2026, 10, 25))
            .purchaseUrl("https://www.coupang.com/vp/products/999?vendorItemId=56")
            .status(OfferStatus.ON_SALE).build());
        minPriceRefresher.refresh(laptop.getId());
        CoupangProductSearchClient client = mock(CoupangProductSearchClient.class);
        List<CoupangProductSearchClient.Product> candidates = IntStream.rangeClosed(57, 66)
            .mapToObj(id -> new CoupangProductSearchClient.Product("999", "다른상품", 900_000L,
                "https://www.coupang.com/vp/products/999?vendorItemId=" + id)).toList();
        when(client.search(laptop.getCode())).thenReturn(candidates);
        Clock clock = Clock.fixed(Instant.parse("2026-10-26T16:00:00Z"), ZoneId.of("Asia/Seoul"));
        var job = new CoupangPriceRefreshJob(client, productOfferService, clock, "https://devica.example");

        // when
        var summary = job.refreshPrices();

        // then
        assertThat(summary).isEqualTo(new CoupangPriceRefreshJob.Summary(0, 0, 1, 0, 0, 0));
        ProductOffer unchanged = productOfferRepository.findById(offer.getId()).orElseThrow();
        assertThat(unchanged.getStatus()).isEqualTo(OfferStatus.ON_SALE);
        assertThat(unchanged.getPrice()).isEqualTo(1_000_000L);
        assertThat(unchanged.getCheckedAt()).isEqualTo(LocalDate.of(2026, 10, 25));
        given().when().get(PATH).then().statusCode(200).body("content.size()", is(1))
            .body("content[0].minPrice", is(1_000_000));
        given().when().get("/api/products/" + laptop.getId()).then().statusCode(200)
            .body("offers[0].price", is(1_000_000)).body("offers[0].checkedAt", is("2026-10-25"));
    }

    @Test
    void 일시품절_상품의_재입고_확인이_실제_목록과_상세_API에_반영된다() {
        // given
        Laptop laptop = laptopOf(laptop().name("재확인대상"));

        productOfferRepository.save(ProductOffer.builder().productId(laptop.getId()).seller(Seller.COUPANG).name("쿠팡")
            .externalItemId("56").price(1_000_000L).checkedAt(LocalDate.of(2026, 10, 25))
            .purchaseUrl("https://www.coupang.com/vp/products/999?vendorItemId=56")
            .status(OfferStatus.TEMPORARILY_SOLD_OUT).build());

        minPriceRefresher.refresh(laptop.getId());

        given().when().get(PATH).then().statusCode(200)
            .body("content[0].name", is("재확인대상")).body("content[0].minPrice", is(1_000_000))
            .body("content[0].priceStatus", is("TEMPORARILY_SOLD_OUT"));
        given().when().get("/api/products/" + laptop.getId()).then().statusCode(200)
            .body("offers[0].status", is("TEMPORARILY_SOLD_OUT")).body("offers[0].checkedAt", is("2026-10-25"));

        // given
        PriceRefreshTarget temporarilySoldOut = productOfferService.findCoupangPriceRefreshTargets().getFirst();

        // when
        productOfferService.refreshCoupangPrice(temporarilySoldOut, 900_000L, LocalDate.of(2026, 10, 27));

        // then
        given().when().get(PATH).then().statusCode(200)
            .body("content[0].name", is("재확인대상")).body("content[0].minPrice", is(900_000))
            .body("content[0].priceStatus", is("ON_SALE"));
        given().when().get("/api/products/" + laptop.getId()).then().statusCode(200)
            .body("offers[0].status", is("ON_SALE"))
            .body("offers[0].price", is(900_000)).body("offers[0].checkedAt", is("2026-10-27"));
    }

    // UC-11: 가격을 확인하고 외부 구매처로 이동할 수 있다
    @Test
    void 상세를_조회하면_품절_단종_판매처까지_상태와_함께_싼_순으로_받는다() {
        // given
        Laptop laptop = laptopRepository.save(laptop().category(category)
            .gpu(gpuRepository.save(gpu().name("Intel Arc 140V").build()))
            .brand("LG")
            .name("gram Pro 16")
            .cpu(cpuRepository.save(cpu().name("Intel Core Ultra 7 255H").coreCount(16).score(20000).build()))
            .memoryGb(32)
            .storageGb(1024)
            .build());

        productOfferRepository.save(onSaleOffer(laptop, 2_990_000L));
        productOfferRepository.save(offer()
            .product(laptop)
            .price(2_850_000L).checkedAt(LocalDate.of(2026, 8, 19))
            .build());
        productOfferRepository.save(offer()
            .product(laptop)
            .price(2_500_000L).status(OfferStatus.TEMPORARILY_SOLD_OUT)
            .build());
        productOfferRepository.save(offer()
            .product(laptop)
            .price(2_000_000L).status(OfferStatus.SOLD_OUT)
            .build());

        // when & then
        given()
            .when().get("/api/products/" + laptop.getId())
            .then().statusCode(200)
            .body("name", is("gram Pro 16"))
            .body("specs.code", contains("OS", "CPU", "GPU", "MEMORY", "STORAGE", "COLOR_GAMUT", "CPU_CORE", "SCREEN_SIZE", "WEIGHT"))
            .body("specs[2].displayValue", is("Intel Arc 140V"))
            .body("offers.price", contains(2_000_000, 2_500_000, 2_850_000, 2_990_000))
            .body("offers.status", contains("SOLD_OUT", "TEMPORARILY_SOLD_OUT", "ON_SALE", "ON_SALE"))
            .body("offers[0].purchaseUrl", is("https://example.com/" + laptop.getCode()))
            .body("offers.checkedAt", contains(null, null, "2026-08-19", null));
    }

    // UC-08: CPU 필터 선택지는 서버의 등급을 쓴다. 등급을 바꿔도 화면을 고치지 않는다
    @Test
    void CPU_등급을_조회하면_OS_별로_낮은_등급부터_받는다() {
        given()
            .when().get("/api/cpu-tiers")
            .then().statusCode(200)
            .body("code", contains("U", "P_HS", "H", "HX", "BASIC", "PRO", "MAX"))
            .body("[0].name", is("저전력 Core Ultra 5 / Ryzen 5"))
            .body("[4].os", is("MAC"));
    }

    @Test
    void GPU_등급을_조회하면_OS_별로_낮은_등급부터_받는다() {
        given()
            .when().get("/api/gpu-tiers")
            .then().statusCode(200)
            .body("code", contains("INTEGRATED", "XX50", "XX60", "BASIC", "PRO", "MAX"))
            .body("[1].name", is("RTX xx50급"))
            .body("[3].os", is("MAC"))
            .body("lowest", contains(true, false, false, true, false, false));
    }

    // UC-08: 브랜드 필터 선택지는 보고 있는 OS 에 있는 브랜드만 준다
    @Test
    void OS를_지정해_브랜드를_조회하면_그_OS의_브랜드만_받는다() {
        // given
        laptopOf(laptop().brand("Apple").os(Os.MAC));
        laptopOf(laptop().brand("LG").os(Os.WINDOWS));
        laptopOf(laptop().brand("ASUS").os(Os.WINDOWS));

        // when & then
        given()
            .queryParam("os", "WINDOWS")
            .when().get("/api/product-categories/LAPTOP/brands")
            .then().statusCode(200)
            .body("", contains("ASUS", "LG"));
    }

    // UC-11: 판매처가 없어도 제품 정보는 볼 수 있다
    @Test
    void 판매_중인_판매처가_없어도_상세를_받는다() {
        // given
        Laptop laptop = laptopOf(laptop().name("판매처없음"));

        // when & then
        given()
            .when().get("/api/products/" + laptop.getId())
            .then().statusCode(200)
            .body("name", is("판매처없음"))
            .body("offers.size()", is(0));
    }

    @ParameterizedTest
    @CsvSource({"STUDENT_STORE, 학생복지스토어", "APPLE_STORE, Apple 공홈"})
    void 새_판매처의_가격이_목록_상세_예산_정렬에_일관되게_반영된다(Seller seller, String sellerName) {
        Laptop subject = laptopOf(laptop().name("새판매처가격"));
        productOfferRepository.save(offer().product(subject).seller(Seller.COUPANG).name("쿠팡").price(500_000L)
            .status(OfferStatus.SOLD_OUT).build());
        ProductOffer winner = saveSellerOffer(subject, seller, sellerName);
        ProductOffer tied = saveSellerOffer(subject, seller, sellerName);
        minPriceRefresher.refresh(subject.getId());
        onSaleLaptop(laptop().name("일반가격"), 1_200_000L);

        given().queryParam("sort", "PRICE_ASC").when().get(PATH).then().statusCode(200)
            .body("content.name", contains("새판매처가격", "일반가격"))
            .body("content[0].minPrice", is(900_000));
        given().queryParam("sort", "PRICE_DESC").when().get(PATH).then().statusCode(200)
            .body("content.name", contains("일반가격", "새판매처가격"));
        given().queryParam("maxPrice", 950_000).when().get(PATH).then().statusCode(200)
            .body("content.name", contains("새판매처가격"));
        given().queryParam("minPrice", 950_000).when().get(PATH).then().statusCode(200)
            .body("content.name", contains("일반가격"));

        given().when().get("/api/products/" + subject.getId()).then().statusCode(200)
            .body("offers.status", contains("SOLD_OUT", "ON_SALE", "ON_SALE"))
            .body("offers[0].name", is("쿠팡"))
            .body("offers.id[1..2]", contains(winner.getId().intValue(), tied.getId().intValue()))
            .body("offers[1].name", is(sellerName))
            .body("offers[1].price", is(900_000))
            .body("offers[1].purchaseUrl", is("https://example.test/product"))
            .body("offers[1].checkedAt", is("2026-10-30"));
    }

    private ProductOffer saveSellerOffer(Laptop laptop, Seller seller, String sellerName) {
        return productOfferRepository.save(ProductOffer.builder().productId(laptop.getId()).seller(seller)
            .name(sellerName)
            .price(900_000L).purchaseUrl("https://example.test/product").status(OfferStatus.ON_SALE)
            .checkedAt(LocalDate.of(2026, 10, 30)).build());
    }

    private void addOnSaleOffer(Product product, long price) {
        productOfferRepository.save(onSaleOffer(product, price));
        minPriceRefresher.refresh(product.getId());
    }

    // 사양 조건 테스트가 등급 하한을 넘겨야 하므로 기본 CPU 를 H 등급 이상으로 둔다
    private Cpu saveCpu() {
        return cpuRepository.save(cpu().score(CpuTier.H.getMinScore()).build());
    }

    private Laptop onSaleLaptop(LaptopBuilder builder) {
        long defaultPrice = 1_000_000L;
        return onSaleLaptop(builder, defaultPrice);
    }

    private Laptop onSaleLaptop(LaptopBuilder builder, long price) {
        return onSaleLaptop(builder, cpu, price);
    }

    private Laptop laptopOf(LaptopBuilder builder) {
        return laptopRepository.save(builder.category(category).cpu(cpu).gpu(gpu).build());
    }

    private Laptop onSaleLaptop(LaptopBuilder builder, Cpu cpu, long price) {
        Laptop laptop = laptopRepository.save(builder.category(category).cpu(cpu).gpu(gpu).build());
        productOfferRepository.save(onSaleOffer(laptop, price));
        minPriceRefresher.refresh(laptop.getId());
        return laptop;
    }

    private Cpu saveCpu(int score) {
        return cpuRepository.save(cpu().score(score).build());
    }
}
