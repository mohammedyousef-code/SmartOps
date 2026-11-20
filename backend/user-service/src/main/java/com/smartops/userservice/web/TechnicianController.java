package com.smartops.userservice.web;

import com.smartops.userservice.domain.Availability;
import com.smartops.userservice.dto.TechnicianResponse;
import com.smartops.userservice.dto.UpdateTechnicianProfileRequest;
import com.smartops.userservice.service.TechnicianService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/technicians")
public class TechnicianController {

    private final TechnicianService service;

    public TechnicianController(TechnicianService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public List<TechnicianResponse> search(@RequestParam(required = false) Long departmentId,
                                           @RequestParam(required = false) Availability availability,
                                           @RequestParam(required = false) String skill) {
        return service.search(departmentId, availability, skill);
    }

    @GetMapping("/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public TechnicianResponse get(@PathVariable Long userId) {
        return service.get(userId);
    }

    @PutMapping("/{userId}/profile")
    @PreAuthorize("hasRole('ADMIN')")
    public TechnicianResponse updateProfile(@PathVariable Long userId,
                                            @Valid @RequestBody UpdateTechnicianProfileRequest request) {
        return service.updateProfile(userId, request);
    }
}
