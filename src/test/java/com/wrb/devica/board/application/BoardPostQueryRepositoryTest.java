package com.wrb.devica.board.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.wrb.devica.board.application.dto.BoardPostSummary;
import com.wrb.devica.common.FlywayTestConfiguration;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("flyway-test")
@Import(FlywayTestConfiguration.class)
@Transactional
class BoardPostQueryRepositoryTest {

    @Autowired
    private BoardPostQueryRepository boardPostQueryRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void 선택한_목적의_게시글만_조회한다() {
        // given
        long purposeId = backendPurposeId();
        jdbcTemplate.update("""
            INSERT INTO usage_purpose (product_category_id, code)
            SELECT product_category_id, 'BOARD_TEST_PURPOSE' FROM usage_purpose WHERE id = ?
            """, purposeId);
        long otherPurposeId = jdbcTemplate.queryForObject(
            "SELECT id FROM usage_purpose WHERE code = 'BOARD_TEST_PURPOSE'", Long.class
        );
        LocalDateTime createdAt = LocalDateTime.of(2026, 10, 1, 12, 0);
        insertPost(purposeId, "선택한 목적의 글", createdAt);
        insertPost(otherPurposeId, "다른 목적의 글", createdAt.plusHours(1));

        // when
        Slice<BoardPostSummary> found = boardPostQueryRepository.findSummariesByUsagePurposeId(
            purposeId, PageRequest.of(0, 20)
        );

        // then
        assertThat(found.getContent()).extracting(BoardPostSummary::title)
            .containsExactly("선택한 목적의 글");
        assertThat(found.hasNext()).isFalse();
    }

    @Test
    void 작성_시각을_우선하고_같은_시각이면_ID_내림차순으로_페이지를_나눈다() {
        // given
        long purposeId = backendPurposeId();
        LocalDateTime createdAt = LocalDateTime.of(2026, 10, 1, 12, 0);
        insertPost(purposeId, "최신 시각", createdAt.plusHours(1));
        insertPost(purposeId, "같은 시각 작은 ID", createdAt);
        insertPost(purposeId, "같은 시각 큰 ID", createdAt);

        // when
        Slice<BoardPostSummary> first = boardPostQueryRepository.findSummariesByUsagePurposeId(
            purposeId, PageRequest.of(0, 2)
        );
        Slice<BoardPostSummary> second = boardPostQueryRepository.findSummariesByUsagePurposeId(
            purposeId, PageRequest.of(1, 2)
        );

        // then
        assertThat(first.getContent()).extracting(BoardPostSummary::title)
            .containsExactly("최신 시각", "같은 시각 큰 ID");
        assertThat(first.hasNext()).isTrue();
        assertThat(second.getContent()).extracting(BoardPostSummary::title)
            .containsExactly("같은 시각 작은 ID");
        assertThat(second.hasNext()).isFalse();
    }

    @Test
    void 글마다_댓글_수를_함께_조회한다() {
        // given
        long purposeId = backendPurposeId();
        LocalDateTime createdAt = LocalDateTime.of(2026, 10, 1, 12, 0);
        insertPost(purposeId, "댓글 없는 글", createdAt);
        insertPost(purposeId, "댓글 두 개", createdAt.plusHours(1));
        long postId = jdbcTemplate.queryForObject("SELECT id FROM board_post WHERE title = '댓글 두 개'", Long.class);
        insertComment(postId);
        insertComment(postId);

        // when
        Slice<BoardPostSummary> found = boardPostQueryRepository.findSummariesByUsagePurposeId(
            purposeId, PageRequest.of(0, 20)
        );

        // then
        assertThat(found.getContent()).extracting(BoardPostSummary::title, BoardPostSummary::commentCount)
            .containsExactly(tuple("댓글 두 개", 2L), tuple("댓글 없는 글", 0L));
    }

    private long backendPurposeId() {
        return jdbcTemplate.queryForObject("""
            SELECT up.id FROM usage_purpose up
            JOIN product_category pc ON pc.id = up.product_category_id
            WHERE pc.code = 'LAPTOP' AND up.code = 'BACKEND_DEVELOPMENT'
            """, Long.class);
    }

    private void insertPost(long purposeId, String title, LocalDateTime createdAt) {
        jdbcTemplate.update("""
            INSERT INTO board_post (usage_purpose_id, title, content, created_at, updated_at)
            VALUES (?, ?, '본문', ?, ?)
            """, purposeId, title, createdAt, createdAt);
    }

    private void insertComment(long postId) {
        jdbcTemplate.update("""
            INSERT INTO board_comment (board_post_id, content, created_at, updated_at)
            VALUES (?, '댓글', NOW(), NOW())
            """, postId);
    }
}
