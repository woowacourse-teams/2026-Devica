package com.wrb.devica.recommendation.domain.judgement;

import com.wrb.devica.product.domain.Os;
import com.wrb.devica.recommendation.domain.survey.Condition;

public record Note(Os os, Condition when, String message) {

    boolean appliesTo(Os target) {
        return os == null || os == target;
    }
}
