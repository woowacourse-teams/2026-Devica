package com.wrb.devica.category.application;

import com.wrb.devica.category.application.dto.ProductCategoryResponse;
import com.wrb.devica.category.domain.ProductCategoryCode;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ProductCategoryService {

    public List<ProductCategoryResponse> findAll() {
        return Arrays.stream(ProductCategoryCode.values())
            .map(ProductCategoryResponse::from)
            .toList();
    }
}
