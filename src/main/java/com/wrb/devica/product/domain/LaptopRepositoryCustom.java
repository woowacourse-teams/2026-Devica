package com.wrb.devica.product.domain;

import com.wrb.devica.product.application.dto.LaptopSearchCondition;
import com.wrb.devica.product.application.dto.ProductSummaryRow;
import com.wrb.devica.product.application.dto.SortType;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;

public interface LaptopRepositoryCustom {

    Slice<ProductSummaryRow> findSummariesWithMinPrice(
        LaptopSearchCondition condition, SortType sort, Pageable pageable);

    Long findMinPrice(LaptopSearchCondition condition);

    List<String> findBrands(Os os);
}
