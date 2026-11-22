package com.smartops.auditservice.web;

import com.smartops.auditservice.dto.AuditEventResponse;
import com.smartops.auditservice.dto.PageResponse;
import com.smartops.auditservice.service.AuditService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/** Consultation seule : le journal d'audit n'expose aucune opération d'écriture. */
@RestController
@RequestMapping("/audit-logs")
@PreAuthorize("hasRole('ADMIN')")
public class AuditController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AuditService service;

    public AuditController(AuditService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<AuditEventResponse> search(@RequestParam(required = false) String eventType,
                                                   @RequestParam(required = false) String entityType,
                                                   @RequestParam(required = false) String entityId,
                                                   @RequestParam(required = false) Long actorId,
                                                   @RequestParam(required = false) Instant from,
                                                   @RequestParam(required = false) Instant to,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "id"));
        return service.search(eventType, entityType, entityId, actorId, from, to, pageable);
    }

    @GetMapping("/{id}")
    public AuditEventResponse get(@PathVariable Long id) {
        return service.get(id);
    }
}
