package com.wrb.devica.product.domain;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LaptopRepository extends JpaRepository<Laptop, Long>, LaptopRepositoryCustom {

    @EntityGraph(attributePaths = {"cpu", "gpu"})
    @Query("SELECT l FROM Laptop l WHERE l.id = :id")
    Optional<Laptop> findWithCpuById(Long id);
}
