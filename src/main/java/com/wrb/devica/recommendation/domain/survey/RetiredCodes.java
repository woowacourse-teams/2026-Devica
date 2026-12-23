package com.wrb.devica.recommendation.domain.survey;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

public record RetiredCodes(List<RetiredCode> codes) {

    public static final RetiredCodes NONE = new RetiredCodes(List.of());

    private static final int KEEP_MONTHS = 6;

    public RetiredCodes {
        if (codes == null) {
            codes = List.of();
        }

        codes = List.copyOf(codes);
    }

    public Stream<RetiredCode> activeOn(LocalDate today) {
        return codes.stream()
            .filter(line -> !line.retiredAt().plusMonths(KEEP_MONTHS).isBefore(today));
    }
}
