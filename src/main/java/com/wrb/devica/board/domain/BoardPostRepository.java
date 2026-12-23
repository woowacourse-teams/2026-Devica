package com.wrb.devica.board.domain;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BoardPostRepository extends JpaRepository<BoardPost, Long> {

    @EntityGraph(attributePaths = {"usagePurpose", "usagePurpose.productCategory"})
    Optional<BoardPost> findWithUsagePurposeById(Long id);
}
