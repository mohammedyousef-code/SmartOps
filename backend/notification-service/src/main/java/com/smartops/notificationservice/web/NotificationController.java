package com.smartops.notificationservice.web;

import com.smartops.notificationservice.dto.DeliveryFailureResponse;
import com.smartops.notificationservice.dto.NotificationResponse;
import com.smartops.notificationservice.dto.PageResponse;
import com.smartops.notificationservice.service.InAppNotificationService;
import com.smartops.notificationservice.support.CurrentUser;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/notifications")
public class NotificationController {

    private static final int MAX_PAGE_SIZE = 100;

    private final InAppNotificationService service;

    public NotificationController(InAppNotificationService service) {
        this.service = service;
    }

    @GetMapping("/me")
    public PageResponse<NotificationResponse> mine(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size,
                                                   @AuthenticationPrincipal Jwt jwt) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "id"));
        return service.list(CurrentUser.from(jwt).id(), unreadOnly, pageable);
    }

    @GetMapping("/me/unread-count")
    public Map<String, Long> unreadCount(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("unread", service.unreadCount(CurrentUser.from(jwt).id()));
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        service.markRead(id, CurrentUser.from(jwt).id());
    }

    @PostMapping("/me/read-all")
    public Map<String, Integer> markAllRead(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("updated", service.markAllRead(CurrentUser.from(jwt).id()));
    }

    @GetMapping("/delivery-failures")
    @PreAuthorize("hasRole('ADMIN')")
    public List<DeliveryFailureResponse> deliveryFailures() {
        return service.deliveryFailures();
    }
}
