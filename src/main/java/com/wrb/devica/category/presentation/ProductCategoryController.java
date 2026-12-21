package com.wrb.devica.category.presentation;

import com.wrb.devica.category.application.ProductCategoryService;
import com.wrb.devica.category.application.dto.ProductCategoryResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/product-categories")
public class ProductCategoryController {

    private final ProductCategoryService productCategoryService;

    @GetMapping
    public ResponseEntity<List<ProductCategoryResponse>> findAll() {
        List<ProductCategoryResponse> productCategories = productCategoryService.findAll().stream()
            .map(ProductCategoryResponse::from).toList();
        return ResponseEntity.ok().body(productCategories);
    }
}
