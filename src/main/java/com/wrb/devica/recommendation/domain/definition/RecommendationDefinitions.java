package com.wrb.devica.recommendation.domain.definition;

import com.wrb.devica.purpose.domain.UsagePurposeCode;
import com.wrb.devica.recommendation.domain.spec.LaptopCondition;
import com.wrb.devica.recommendation.domain.spec.LaptopRecommender;
import com.wrb.devica.recommendation.domain.spec.LaptopRequirement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class RecommendationDefinitions {

    private final Map<UsagePurposeCode, RecommendationDefinition> purposes;

    public static RecommendationDefinitions of(Map<UsagePurposeCode, RecommendationDefinition> purposes) {
        Set<String> requirements = Arrays.stream(LaptopRequirement.values())
            .map(Enum::name)
            .collect(Collectors.toSet());

        Map<String, Set<String>> conditions = Arrays.stream(LaptopCondition.values())
            .collect(Collectors.toMap(Enum::name, LaptopCondition::allowedValues));

        return new RecommendationDefinitions(purposes, requirements, conditions);
    }

    public RecommendationDefinitions(Map<UsagePurposeCode, RecommendationDefinition> purposes,
                                     Set<String> requirements, Map<String, Set<String>> conditions) {
        List<String> errors = new ArrayList<>();

        purposes.forEach((code, definition) ->
            new RecommendationDefinitionValidator(requirements, conditions).validate(definition)
                .forEach(error -> errors.add(code + ": " + error)));

        purposes.forEach((code, definition) ->
            LaptopRecommender.findUnsupported(definition.interpretation())
                .forEach(error -> errors.add(code + ": " + error)));

        purposes.forEach((code, definition) ->
            LaptopRecommender.findRulesWithoutRange(definition.interpretation(), definition.rules())
                .forEach(error -> errors.add(code + ": " + error)));

        if (!errors.isEmpty()) {
            throw new IllegalStateException("추천 콘텐츠가 올바르지 않습니다.\n" + String.join("\n", errors));
        }

        this.purposes = Map.copyOf(purposes);
    }

    public RecommendationDefinition get(UsagePurposeCode code) {
        return purposes.get(code);
    }
}
