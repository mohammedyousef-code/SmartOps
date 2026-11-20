package com.smartops.userservice.repository;

import com.smartops.userservice.domain.Skill;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface SkillRepository extends JpaRepository<Skill, Long> {

    boolean existsByCode(String code);

    List<Skill> findByCodeIn(Collection<String> codes);
}
