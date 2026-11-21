package com.smartops.interventionservice.web;

import com.smartops.interventionservice.domain.InterventionStatus;
import com.smartops.interventionservice.dto.AddActionRequest;
import com.smartops.interventionservice.dto.CancelRequest;
import com.smartops.interventionservice.dto.CompleteRequest;
import com.smartops.interventionservice.dto.CreateInterventionRequest;
import com.smartops.interventionservice.dto.InterventionResponse;
import com.smartops.interventionservice.dto.PageResponse;
import com.smartops.interventionservice.dto.UpdateInterventionRequest;
import com.smartops.interventionservice.service.InterventionService;
import com.smartops.interventionservice.support.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/interventions")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'TECHNICIAN')")
public class InterventionController {

    private static final int MAX_PAGE_SIZE = 100;

    private final InterventionService service;

    public InterventionController(InterventionService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('TECHNICIAN')")
    public InterventionResponse create(@Valid @RequestBody CreateInterventionRequest request,
                                       @AuthenticationPrincipal Jwt jwt) {
        return service.create(request, CurrentUser.from(jwt), jwt.getTokenValue());
    }

    @GetMapping
    public PageResponse<InterventionResponse> list(@RequestParam(required = false) Long ticketId,
                                                   @RequestParam(required = false) InterventionStatus status,
                                                   @RequestParam(required = false) Long technicianId,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size,
                                                   @AuthenticationPrincipal Jwt jwt) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));
        return service.search(ticketId, status, technicianId, CurrentUser.from(jwt), pageable);
    }

    @GetMapping("/{id}")
    public InterventionResponse get(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return service.get(id, CurrentUser.from(jwt));
    }

    @PutMapping("/{id}")
    public InterventionResponse update(@PathVariable Long id, @Valid @RequestBody UpdateInterventionRequest request,
                                       @AuthenticationPrincipal Jwt jwt) {
        return service.update(id, request, CurrentUser.from(jwt));
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasRole('TECHNICIAN')")
    public InterventionResponse start(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return service.start(id, CurrentUser.from(jwt));
    }

    @PostMapping("/{id}/actions")
    @PreAuthorize("hasRole('TECHNICIAN')")
    public InterventionResponse addAction(@PathVariable Long id, @Valid @RequestBody AddActionRequest request,
                                          @AuthenticationPrincipal Jwt jwt) {
        return service.addAction(id, request.description(), CurrentUser.from(jwt));
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasRole('TECHNICIAN')")
    public InterventionResponse complete(@PathVariable Long id, @Valid @RequestBody CompleteRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        return service.complete(id, request, CurrentUser.from(jwt));
    }

    @PostMapping("/{id}/cancel")
    public InterventionResponse cancel(@PathVariable Long id, @Valid @RequestBody CancelRequest request,
                                       @AuthenticationPrincipal Jwt jwt) {
        return service.cancel(id, request.reason(), CurrentUser.from(jwt));
    }
}
