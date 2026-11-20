package com.smartops.ticketservice.repository;

import com.smartops.ticketservice.domain.AssignmentRejection;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssignmentRejectionRepository extends JpaRepository<AssignmentRejection, Long> {
}
