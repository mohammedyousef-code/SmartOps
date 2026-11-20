package com.smartops.ticketservice.repository;

import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.SlaPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SlaPolicyRepository extends JpaRepository<SlaPolicy, Priority> {
}
