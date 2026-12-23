package com.wrb.devica.purpose.application;

import com.wrb.devica.category.domain.ProductCategoryCode;
import com.wrb.devica.purpose.application.dto.UsagePurposeResponse;
import com.wrb.devica.purpose.domain.UsagePurposeCode;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class UsagePurposeService {

    public List<UsagePurposeResponse> findByCategoryCode(String categoryCode) {
        return UsagePurposeCode.findByCategory(ProductCategoryCode.from(categoryCode)).stream()
            .map(UsagePurposeResponse::from)
            .toList();
    }
}
