package com.smartops.ticketservice.web;

import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.dto.SlaPolicyRequest;
import com.smartops.ticketservice.dto.SlaPolicyResponse;
import com.smartops.ticketservice.service.SlaService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/sla-policies")
public class SlaPolicyController {

    private final SlaService service;

    public SlaPolicyController(SlaService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public List<SlaPolicyResponse> list() {
        return service.list();
    }

    @PutMapping("/{priority}")
    @PreAuthorize("hasRole('ADMIN')")
    public SlaPolicyResponse update(@PathVariable Priority priority, @Valid @RequestBody SlaPolicyRequest request) {
        return service.update(priority, request);
    }
}
