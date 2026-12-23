package com.wrb.devica.recommendation.domain.spec;

import java.util.List;

public record Recommendation(List<RecommendedSpec> specs, boolean answersOutdated) {
}
