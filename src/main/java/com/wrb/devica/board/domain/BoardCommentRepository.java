package com.wrb.devica.board.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BoardCommentRepository extends JpaRepository<BoardComment, Long> {

    List<BoardComment> findByBoardPost_IdOrderByIdAsc(Long boardPostId);
}
