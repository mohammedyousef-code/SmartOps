package com.smartops.ticketservice.repository;

import com.smartops.ticketservice.domain.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    boolean existsByCode(String code);

    Optional<Category> findByCode(String code);

    List<Category> findByActiveTrueOrderByName();
}
