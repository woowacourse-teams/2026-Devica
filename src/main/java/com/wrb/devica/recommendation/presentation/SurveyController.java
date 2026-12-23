package com.wrb.devica.recommendation.presentation;

import com.wrb.devica.recommendation.application.RecommendationService;
import com.wrb.devica.recommendation.application.dto.SurveyStepsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/usage-purposes/{purposeCode}/survey")
public class SurveyController {

    private final RecommendationService recommendationService;

    @GetMapping
    public ResponseEntity<SurveyStepsResponse> findSurvey(@PathVariable String purposeCode) {
        SurveyStepsResponse surveyStepsResponse = recommendationService.findSurvey(purposeCode);
        return ResponseEntity.ok().body(surveyStepsResponse);
    }
}
