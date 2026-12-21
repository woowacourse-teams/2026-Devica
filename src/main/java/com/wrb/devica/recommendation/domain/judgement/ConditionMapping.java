package com.wrb.devica.recommendation.domain.judgement;

import com.wrb.devica.recommendation.domain.survey.Condition;


public record ConditionMapping(String criterion, String value, Condition when) {
}
