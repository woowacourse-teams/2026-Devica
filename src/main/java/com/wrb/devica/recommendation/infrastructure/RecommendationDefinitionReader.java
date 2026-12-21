package com.wrb.devica.recommendation.infrastructure;

import com.wrb.devica.recommendation.domain.definition.RecommendationDefinition;
import com.wrb.devica.recommendation.domain.survey.RetiredCodes;
import com.wrb.devica.recommendation.domain.survey.Survey;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.nodes.Tag;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

public final class RecommendationDefinitionReader {

    private static final JsonMapper MAPPER = JsonMapper.builder()
        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .build();

    private RecommendationDefinitionReader() {
    }

    public static RecommendationDefinition readDefinition(InputStream input) {
        try {
            byte[] bytes = input.readAllBytes();
            RecommendationDefinition definition =
                MAPPER.convertValue(new Yaml().load(new String(bytes, StandardCharsets.UTF_8)),
                    RecommendationDefinition.class);
            Survey survey = definition.survey().withVersion(versionOf(bytes));
            return new RecommendationDefinition(survey, definition.rules(), definition.mappings(), definition.notes(),
                definition.basis(), definition.interpretation());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static RetiredCodes readRetired(InputStream input) {
        Object yaml = new Yaml(new DatesAsText()).load(input);

        if (yaml == null) {
            return RetiredCodes.NONE;
        }

        return MAPPER.convertValue(yaml, RetiredCodes.class);
    }

    private static String versionOf(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).substring(0, 12);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static class DatesAsText extends SafeConstructor {

        DatesAsText() {
            super(new LoaderOptions());
            yamlConstructors.put(Tag.TIMESTAMP, new ConstructYamlStr());
        }
    }
}
