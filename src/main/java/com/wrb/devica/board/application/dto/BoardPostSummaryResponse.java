package com.wrb.devica.board.application.dto;

import com.wrb.devica.board.domain.BoardPostSummary;
import java.time.LocalDateTime;

public record BoardPostSummaryResponse(Long id, String title, LocalDateTime createdAt, long commentCount) {

    public static BoardPostSummaryResponse from(BoardPostSummary summary) {
        return new BoardPostSummaryResponse(summary.id(), summary.title(), summary.createdAt(), summary.commentCount());
    }
}
