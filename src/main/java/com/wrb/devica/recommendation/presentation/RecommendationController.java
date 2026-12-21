package com.wrb.devica.recommendation.presentation;

import com.wrb.devica.recommendation.application.RecommendationService;
import com.wrb.devica.recommendation.application.dto.RecommendationResponse;
import com.wrb.devica.recommendation.domain.Recommendation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/usage-purposes/{purposeCode}/recommendation")
public class RecommendationController {

    private final RecommendationService recommendationService;

    @GetMapping
    public ResponseEntity<RecommendationResponse> recommend(
        @PathVariable String purposeCode,
        @RequestParam MultiValueMap<String, String> answers
    ) {
        Recommendation recommendation = recommendationService.recommend(purposeCode, answers);
        return ResponseEntity.ok().body(RecommendationResponse.from(recommendation));
    }
}
