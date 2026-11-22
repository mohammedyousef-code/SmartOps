package com.smartops.notificationservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.notificationservice.domain.Notification;
import com.smartops.notificationservice.domain.Recipient;
import com.smartops.notificationservice.repository.NotificationRepository;
import com.smartops.notificationservice.repository.RecipientRepository;
import com.smartops.notificationservice.support.EventEnvelope;
import com.smartops.notificationservice.support.InvalidEventException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Instant T0 = Instant.parse("2026-11-21T10:00:00Z");

    @Mock
    RecipientRepository recipients;
    @Mock
    NotificationRepository notifications;
    @Mock
    IdempotencyService idempotency;

    NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(recipients, notifications, idempotency);
    }

    private static EventEnvelope event(String type, String dataJson) {
        return EventEnvelope.parse(MAPPER, "{\"eventId\":\"aaaaaaaa-0000-0000-0000-000000000001\",\"eventType\":\""
                + type + "\",\"version\":1,\"occurredAt\":\"2026-11-21T10:00:00Z\",\"correlationId\":\"corr-12345\","
                + "\"producer\":\"ticket-service\",\"data\":" + dataJson + "}");
    }

    private static final String TICKET = "\"ticketId\":42,\"reference\":\"TCK-2026-000042\",\"title\":\"Wi-Fi HS\","
            + "\"category\":\"NETWORK\",\"priority\":\"HIGH\",\"createdBy\":10,\"createdByEmail\":\"emp@x.com\"";

    private static Recipient recipient(long id, String email, String name, String role, boolean active) {
        return new Recipient(id, email, name, role, active, T0);
    }

    @Test
    void duplicateEventCreatesNothing() {
        when(idempotency.markProcessed(any(), any())).thenReturn(false);

        int created = service.handle(event("TicketCreated", "{" + TICKET + "}"));

        assertThat(created).isZero();
        verify(notifications, never()).save(any(Notification.class));
    }

    @Test
    void ticketCreatedNotifiesCreatorAndAdmins() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        when(recipients.findById(10L)).thenReturn(Optional.of(recipient(10, "emp@x.com", "Sara Idrissi", "EMPLOYEE", true)));
        when(recipients.findByRoleAndActiveTrue("ADMIN")).thenReturn(List.of(recipient(1, "admin@x.com", "Admin SmartOps", "ADMIN", true)));

        int created = service.handle(event("TicketCreated", "{" + TICKET + "}"));

        assertThat(created).isEqualTo(2);
        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notifications, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(Notification::getRecipientEmail)
                .containsExactlyInAnyOrder("emp@x.com", "admin@x.com");
        assertThat(saved.getAllValues()).allSatisfy(n -> {
            assertThat(n.isInApp()).isTrue();
            assertThat(n.getTicketId()).isEqualTo(42L);
            assertThat(n.getBody()).contains("Bonjour").contains("Wi-Fi HS");
        });
    }

    @Test
    void theActorIsNotNotifiedOfHisOwnAction() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        when(recipients.findById(10L)).thenReturn(Optional.of(recipient(10, "emp@x.com", "Sara Idrissi", "EMPLOYEE", true)));
        when(recipients.findById(20L)).thenReturn(Optional.of(recipient(20, "tech@x.com", "Karim Alaoui", "TECHNICIAN", true)));

        service.handle(event("TicketUpdated", "{" + TICKET + ",\"assignedTo\":20,"
                + "\"changes\":{\"status\":{\"from\":\"ASSIGNED\",\"to\":\"IN_PROGRESS\"}},\"actorId\":20}"));

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).save(saved.capture());
        assertThat(saved.getValue().getRecipientEmail()).isEqualTo("emp@x.com");
    }

    @Test
    void fallsBackToTheEmailCarriedByTheEventWhenTheLocalCopyIsMissing() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        when(recipients.findById(10L)).thenReturn(Optional.empty());
        when(recipients.findByRoleAndActiveTrue("ADMIN")).thenReturn(List.of());

        int created = service.handle(event("TicketCreated", "{" + TICKET + "}"));

        assertThat(created).isEqualTo(1);
        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).save(saved.capture());
        assertThat(saved.getValue().getRecipientEmail()).isEqualTo("emp@x.com");
    }

    @Test
    void inactiveRecipientsAreSkipped() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        when(recipients.findById(10L)).thenReturn(Optional.of(recipient(10, "emp@x.com", "Sara Idrissi", "EMPLOYEE", false)));
        when(recipients.findByRoleAndActiveTrue("ADMIN")).thenReturn(List.of());

        int created = service.handle(event("TicketCreated", "{" + TICKET + "}"));

        assertThat(created).isZero();
    }

    @Test
    void sameAddressIsNotNotifiedTwice() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        Recipient admin = recipient(10, "emp@x.com", "Sara Idrissi", "ADMIN", true);
        when(recipients.findById(10L)).thenReturn(Optional.of(admin));
        when(recipients.findByRoleAndActiveTrue("ADMIN")).thenReturn(List.of(admin));

        assertThat(service.handle(event("TicketCreated", "{" + TICKET + "}"))).isEqualTo(1);
    }

    @Test
    void directEmailRequestsAreStoredWithoutInAppNotification() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);

        service.handle(event("NotificationRequested", "{\"type\":\"PASSWORD_RESET\",\"recipientEmail\":\"sara@x.com\","
                + "\"subject\":\"Réinitialisation\",\"body\":\"Voici votre lien\"}"));

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(notifications).save(saved.capture());
        assertThat(saved.getValue().isInApp()).isFalse();
        assertThat(saved.getValue().getRecipientId()).isNull();
        assertThat(saved.getValue().getTitle()).isEqualTo("Réinitialisation");
        assertThat(saved.getValue().getBody()).isEqualTo("Voici votre lien");
    }

    @Test
    void incompleteDirectEmailRequestIsRejectedSoItEndsInTheDlq() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);

        assertThatThrownBy(() -> service.handle(event("NotificationRequested", "{\"subject\":\"x\"}")))
                .isInstanceOf(InvalidEventException.class);
    }

    @Test
    void eventsWithoutNotificationAreIgnored() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);

        assertThat(service.handle(event("TicketAnalyzed", "{}"))).isZero();
        verify(notifications, never()).save(any(Notification.class));
    }
}
