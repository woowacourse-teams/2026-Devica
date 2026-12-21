package com.wrb.devica.board.application.dto;

import java.time.LocalDateTime;

public record BoardPostSummary(Long id, String title, LocalDateTime createdAt, long commentCount) {
}
