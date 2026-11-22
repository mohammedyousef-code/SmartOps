package com.smartops.notificationservice.repository;

import com.smartops.notificationservice.domain.ProcessedEvent;
import com.smartops.notificationservice.domain.ProcessedEventId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, ProcessedEventId> {
}
