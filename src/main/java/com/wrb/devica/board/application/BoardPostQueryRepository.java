package com.wrb.devica.board.application;

import com.wrb.devica.board.application.dto.BoardPostSummary;
import com.wrb.devica.board.domain.BoardPost;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface BoardPostQueryRepository extends Repository<BoardPost, Long> {

    @Query("""
        SELECT new com.wrb.devica.board.application.dto.BoardPostSummary(
            p.id, p.title, p.createdAt,
            (SELECT COUNT(c) FROM BoardComment c WHERE c.boardPost = p)
        )
        FROM BoardPost p
        WHERE p.usagePurpose.id = :usagePurposeId
        ORDER BY p.createdAt DESC, p.id DESC
        """)
    Slice<BoardPostSummary> findSummariesByUsagePurposeId(Long usagePurposeId, Pageable pageable);
}
