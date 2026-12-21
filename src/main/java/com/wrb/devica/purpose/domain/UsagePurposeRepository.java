package com.wrb.devica.purpose.domain;

import com.wrb.devica.category.domain.ProductCategoryCode;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsagePurposeRepository extends JpaRepository<UsagePurpose, Long> {

    Optional<UsagePurpose> findByProductCategory_CodeAndCode(ProductCategoryCode categoryCode,
                                                            UsagePurposeCode purposeCode);
}
