package com.smartops.userservice.web;

import com.smartops.userservice.domain.Role;
import com.smartops.userservice.dto.ChangePasswordRequest;
import com.smartops.userservice.dto.CreateUserRequest;
import com.smartops.userservice.dto.PageResponse;
import com.smartops.userservice.dto.SetActiveRequest;
import com.smartops.userservice.dto.UpdateProfileRequest;
import com.smartops.userservice.dto.UpdateUserRequest;
import com.smartops.userservice.dto.UserResponse;
import com.smartops.userservice.service.UserService;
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

import java.util.Map;

@RestController
@RequestMapping("/users")
public class UserController {

    private static final int MAX_PAGE_SIZE = 100;

    private final UserService service;

    public UserController(UserService service) {
        this.service = service;
    }

    // ----- Administration (ADMIN) -----

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<UserResponse> list(@RequestParam(required = false) Role role,
                                           @RequestParam(required = false) Long departmentId,
                                           @RequestParam(required = false) Boolean active,
                                           @RequestParam(required = false) String q,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return service.search(role, departmentId, active, q,
                PageRequest.of(Math.max(page, 0), safeSize, Sort.by("id")));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse create(@Valid @RequestBody CreateUserRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest request,
                               @AuthenticationPrincipal Jwt jwt) {
        return service.update(id, request, actorId(jwt));
    }

    @PatchMapping("/{id}/active")
    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse setActive(@PathVariable Long id, @Valid @RequestBody SetActiveRequest request,
                                  @AuthenticationPrincipal Jwt jwt) {
        return service.setActive(id, request.active(), actorId(jwt));
    }

    /** Republie un événement user.updated par utilisateur (resynchronisation des consommateurs). */
    @PostMapping("/resync-events")
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Integer> resyncEvents() {
        return Map.of("published", service.republishAll());
    }

    // ----- Profil personnel (tout utilisateur authentifié) -----

    @PutMapping("/me")
    public UserResponse updateMe(@Valid @RequestBody UpdateProfileRequest request, @AuthenticationPrincipal Jwt jwt) {
        return service.updateMe(actorId(jwt), request);
    }

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@Valid @RequestBody ChangePasswordRequest request, @AuthenticationPrincipal Jwt jwt) {
        service.changePassword(actorId(jwt), request);
    }

    private static Long actorId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
