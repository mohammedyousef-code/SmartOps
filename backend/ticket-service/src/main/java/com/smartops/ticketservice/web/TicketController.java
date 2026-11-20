package com.smartops.ticketservice.web;

import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.TicketStatus;
import com.smartops.ticketservice.dto.ActionRequest;
import com.smartops.ticketservice.dto.AssignRequest;
import com.smartops.ticketservice.dto.CandidateResponse;
import com.smartops.ticketservice.dto.ClassificationRequest;
import com.smartops.ticketservice.dto.CreateTicketRequest;
import com.smartops.ticketservice.dto.EstimateRequest;
import com.smartops.ticketservice.dto.HistoryResponse;
import com.smartops.ticketservice.dto.PageResponse;
import com.smartops.ticketservice.dto.TicketFilter;
import com.smartops.ticketservice.dto.TicketResponse;
import com.smartops.ticketservice.service.AssignmentService;
import com.smartops.ticketservice.service.TicketService;
import com.smartops.ticketservice.service.TicketWorkflowService;
import com.smartops.ticketservice.support.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/tickets")
public class TicketController {

    private static final int MAX_PAGE_SIZE = 100;

    private final TicketService ticketService;
    private final TicketWorkflowService workflow;
    private final AssignmentService assignmentService;

    public TicketController(TicketService ticketService, TicketWorkflowService workflow,
                            AssignmentService assignmentService) {
        this.ticketService = ticketService;
        this.workflow = workflow;
        this.assignmentService = assignmentService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TicketResponse create(@Valid @RequestBody CreateTicketRequest request, @AuthenticationPrincipal Jwt jwt) {
        return ticketService.create(request, CurrentUser.from(jwt));
    }

    @GetMapping
    public PageResponse<TicketResponse> list(@RequestParam(required = false) TicketStatus status,
                                             @RequestParam(required = false) Priority priority,
                                             @RequestParam(required = false) Long categoryId,
                                             @RequestParam(required = false) Long departmentId,
                                             @RequestParam(required = false) Long assignedTo,
                                             @RequestParam(required = false) Long createdBy,
                                             @RequestParam(required = false) String q,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size,
                                             @AuthenticationPrincipal Jwt jwt) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));
        TicketFilter filter = new TicketFilter(status, priority, categoryId, departmentId, assignedTo, createdBy, q);
        return ticketService.search(CurrentUser.from(jwt), filter, pageable);
    }

    @GetMapping("/{id}")
    public TicketResponse get(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return ticketService.get(id, CurrentUser.from(jwt));
    }

    @GetMapping("/{id}/history")
    public List<HistoryResponse> history(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return ticketService.history(id, CurrentUser.from(jwt));
    }

    @PatchMapping("/{id}/classification")
    @PreAuthorize("hasRole('ADMIN')")
    public TicketResponse classify(@PathVariable Long id, @RequestBody ClassificationRequest request,
                                   @AuthenticationPrincipal Jwt jwt) {
        return ticketService.updateClassification(id, request, CurrentUser.from(jwt));
    }

    @PutMapping("/{id}/estimate")
    public TicketResponse estimate(@PathVariable Long id, @Valid @RequestBody EstimateRequest request,
                                   @AuthenticationPrincipal Jwt jwt) {
        return ticketService.updateEstimate(id, request, CurrentUser.from(jwt));
    }

    @PostMapping("/{id}/assign")
    @PreAuthorize("hasRole('ADMIN')")
    public TicketResponse assign(@PathVariable Long id, @Valid @RequestBody AssignRequest request,
                                 @AuthenticationPrincipal Jwt jwt) {
        return assignmentService.assign(id, request.technicianId(), jwt.getTokenValue(), CurrentUser.from(jwt));
    }

    @GetMapping("/{id}/assignment-candidates")
    @PreAuthorize("hasRole('ADMIN')")
    public List<CandidateResponse> candidates(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return assignmentService.candidates(id, jwt.getTokenValue());
    }

    @PostMapping("/{id}/actions")
    public TicketResponse action(@PathVariable Long id, @Valid @RequestBody ActionRequest request,
                                 @AuthenticationPrincipal Jwt jwt) {
        return workflow.performAction(id, request, CurrentUser.from(jwt));
    }
}
