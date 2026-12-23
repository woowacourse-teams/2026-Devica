package com.wrb.devica.product.application;

import com.wrb.devica.product.application.dto.LaptopSearchCondition;
import com.wrb.devica.product.application.dto.ProductSummaryRow;
import com.wrb.devica.product.application.dto.SortType;
import com.wrb.devica.product.domain.Os;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;

public interface LaptopQueryRepository {

    Slice<ProductSummaryRow> findSummariesWithMinPrice(
        LaptopSearchCondition condition, SortType sort, Pageable pageable);

    Long findMinPrice(LaptopSearchCondition condition);

    List<String> findBrands(Os os);
}
