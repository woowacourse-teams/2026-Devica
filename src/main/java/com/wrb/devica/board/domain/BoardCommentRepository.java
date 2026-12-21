package com.wrb.devica.board.domain;

import com.wrb.devica.board.application.dto.BoardCommentResponse;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BoardCommentRepository extends JpaRepository<BoardComment, Long> {

    List<BoardCommentResponse> findByBoardPost_IdOrderByIdAsc(Long boardPostId);
}
