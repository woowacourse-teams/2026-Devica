package com.wrb.devica.board.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.wrb.devica.common.FlywayTestConfiguration;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("flyway-test")
@Import(FlywayTestConfiguration.class)
@Transactional
class BoardPostRepositoryTest {

    @Autowired
    private BoardPostRepository boardPostRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Test
    void 상세와_연관_정보를_함께_조회해_영속성_컨텍스트_밖에서도_읽을_수_있다() {
        // given
        long purposeId = backendPurposeId();
        insertPost(purposeId, "상세 조회", LocalDateTime.of(2026, 10, 1, 12, 0));
        long postId = jdbcTemplate.queryForObject("SELECT id FROM board_post WHERE title = '상세 조회'", Long.class);

        // when
        BoardPost found = boardPostRepository.findWithUsagePurposeById(postId).orElseThrow();
        entityManager.clear();

        // then
        assertThat(found.getContent()).isEqualTo("본문");
        assertThat(found.getUsagePurpose().getCode().name()).isEqualTo("BACKEND_DEVELOPMENT");
        assertThat(found.getUsagePurpose().getProductCategory().getCode().name()).isEqualTo("LAPTOP");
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
}
