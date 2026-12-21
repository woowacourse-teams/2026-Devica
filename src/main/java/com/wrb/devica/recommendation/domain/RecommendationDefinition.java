package com.wrb.devica.recommendation.domain;

import com.wrb.devica.product.domain.Os;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public record RecommendationDefinition(Survey survey, List<Rule> rules, List<ConditionMapping> mappings,
                                       List<Note> notes, List<Basis> basis, LaptopInterpretation interpretation) {

    public RecommendationDefinition {
        if (notes == null) {
            notes = List.of();
        }
        if (basis == null) {
            basis = List.of();
        }
    }

    public RecommendationDefinition withRetired(RetiredCodes retired) {
        return new RecommendationDefinition(survey.withRetired(retired), rules, mappings, notes, basis,
            interpretation);
    }

    public Map<String, Basis> basisOf(Os os) {
        Map<String, Basis> items = new HashMap<>();
        basis.stream().filter(each -> each.os() == null).forEach(each -> items.put(each.item(), each));
        basis.stream().filter(each -> each.os() == os).forEach(each -> items.put(each.item(), each));
        return items;
    }
}
