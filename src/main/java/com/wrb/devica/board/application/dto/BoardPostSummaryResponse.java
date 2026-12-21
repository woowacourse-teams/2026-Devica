package com.wrb.devica.board.application.dto;

import java.time.LocalDateTime;

public record BoardPostSummaryResponse(Long id, String title, LocalDateTime createdAt, long commentCount) {
}
