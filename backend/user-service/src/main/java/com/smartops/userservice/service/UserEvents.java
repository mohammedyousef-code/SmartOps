package com.smartops.userservice.service;

import com.smartops.userservice.domain.User;
import com.smartops.userservice.support.Events;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Événements utilisateur publiés via l'outbox (dans la transaction de l'appelant). Le notification-service
 * s'en sert pour maintenir sa copie locale des destinataires, sans jamais appeler le user-service.
 */
@Component
public class UserEvents {

    private final OutboxService outbox;

    public UserEvents(OutboxService outbox) {
        this.outbox = outbox;
    }

    public void created(User user) {
        outbox.record("UserCreated", "user.created", user.getId(), data(user));
    }

    public void updated(User user) {
        outbox.record("UserUpdated", "user.updated", user.getId(), data(user));
    }

    public void deactivated(User user) {
        outbox.record("UserDeactivated", "user.deactivated", user.getId(), data(user));
    }

    private static Map<String, Object> data(User user) {
        return Events.data(
                "userId", user.getId(),
                "email", user.getEmail(),
                "firstName", user.getFirstName(),
                "lastName", user.getLastName(),
                "role", user.getRole().name(),
                "departmentId", user.getDepartment() == null ? null : user.getDepartment().getId(),
                "active", user.isActive());
    }
}
