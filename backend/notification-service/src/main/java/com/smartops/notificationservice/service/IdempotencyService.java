package com.smartops.notificationservice.service;

import com.smartops.notificationservice.domain.ProcessedEvent;
import com.smartops.notificationservice.domain.ProcessedEventId;
import com.smartops.notificationservice.repository.ProcessedEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import java.time.Instant;

@Service
public class IdempotencyService {

    private final ProcessedEventRepository repository;

    public IdempotencyService(ProcessedEventRepository repository) {
        this.repository = repository;
    }

    /**
     * Marque l'événement comme traité DANS la transaction de l'effet métier (tout ou rien).
     * Renvoie false si cet événement a déjà été traité par ce consommateur (doublon à ignorer).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean markProcessed(String eventId, String consumer) {
        if (repository.existsById(new ProcessedEventId(eventId, consumer))) {
            return false;
        }
        repository.save(new ProcessedEvent(eventId, consumer, Instant.now()));
        return true;
    }
}
