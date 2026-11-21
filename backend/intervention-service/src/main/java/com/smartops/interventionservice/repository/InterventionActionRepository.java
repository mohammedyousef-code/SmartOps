package com.smartops.interventionservice.repository;

import com.smartops.interventionservice.domain.InterventionAction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InterventionActionRepository extends JpaRepository<InterventionAction, Long> {

    List<InterventionAction> findByInterventionIdOrderByIdAsc(Long interventionId);
}
