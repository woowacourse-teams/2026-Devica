package com.wrb.devica.recommendation.domain.judgement;

import com.wrb.devica.product.domain.Os;
import com.wrb.devica.recommendation.domain.survey.Condition;

public record Rule(String criterion, int weight, Condition when, String reason, Os os) {

    boolean appliesTo(Os target) {
        return os == null || os == target;
    }
}
