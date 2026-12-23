package com.wrb.devica.recommendation.infrastructure;

import com.wrb.devica.purpose.domain.UsagePurposeCode;
import com.wrb.devica.recommendation.domain.definition.RecommendationDefinition;
import com.wrb.devica.recommendation.domain.definition.RecommendationDefinitions;
import com.wrb.devica.recommendation.domain.survey.RetiredCodes;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

@Configuration
public class RecommendationConfig {

    private static final String PURPOSE_PATH = "recommendation/purposes/%s.yml";
    private static final String RETIRED_PATH = "recommendation/purposes/%s.retired.yml";

    @Bean
    public RecommendationDefinitions recommendationDefinitions() {
        Map<UsagePurposeCode, RecommendationDefinition> purposes = new EnumMap<>(UsagePurposeCode.class);

        for (UsagePurposeCode code : UsagePurposeCode.values()) {
            purposes.put(code, read(code).withRetired(readRetired(code)));
        }

        return RecommendationDefinitions.of(purposes);
    }

    private RecommendationDefinition read(UsagePurposeCode code) {
        String path = PURPOSE_PATH.formatted(code);

        try (InputStream input = new ClassPathResource(path).getInputStream()) {
            return RecommendationDefinitionReader.readDefinition(input);
        } catch (IOException e) {
            throw new UncheckedIOException("추천 콘텐츠 파일을 읽지 못했습니다: " + path, e);
        }
    }

    private RetiredCodes readRetired(UsagePurposeCode code) {
        ClassPathResource resource = new ClassPathResource(RETIRED_PATH.formatted(code));

        if (!resource.exists()) {
            return RetiredCodes.NONE;
        }

        try (InputStream input = resource.getInputStream()) {
            return RecommendationDefinitionReader.readRetired(input);
        } catch (IOException e) {
            throw new UncheckedIOException("지운 코드 목록 파일을 읽지 못했습니다: " + resource.getPath(), e);
        }
    }
}
