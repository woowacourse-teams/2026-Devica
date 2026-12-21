package com.wrb.devica.board.application.dto;

import com.wrb.devica.board.domain.BoardComment;
import java.time.LocalDateTime;

public record BoardCommentResponse(Long id, String content, LocalDateTime createdAt) {

    public static BoardCommentResponse from(BoardComment comment) {
        return new BoardCommentResponse(comment.getId(), comment.getContent(), comment.getCreatedAt());
    }
}
