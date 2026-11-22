package com.smartops.ticketservice.repository;

import com.smartops.ticketservice.domain.ProcessedEvent;
import com.smartops.ticketservice.domain.ProcessedEventId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, ProcessedEventId> {
}
