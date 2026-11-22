package com.smartops.notificationservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartops.notificationservice.domain.Recipient;
import com.smartops.notificationservice.repository.RecipientRepository;
import com.smartops.notificationservice.support.EventEnvelope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserEventHandlerTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Mock
    RecipientRepository recipients;
    @Mock
    IdempotencyService idempotency;

    UserEventHandler handler;

    @BeforeEach
    void setUp() {
        handler = new UserEventHandler(recipients, idempotency);
    }

    private static EventEnvelope event(String type, String occurredAt, boolean active) {
        return EventEnvelope.parse(MAPPER, "{\"eventId\":\"bbbbbbbb-0000-0000-0000-000000000001\",\"eventType\":\"" + type
                + "\",\"version\":1,\"occurredAt\":\"" + occurredAt + "\",\"producer\":\"user-service\",\"data\":"
                + "{\"userId\":7,\"email\":\"sara@x.com\",\"firstName\":\"Sara\",\"lastName\":\"Idrissi\","
                + "\"role\":\"EMPLOYEE\",\"departmentId\":1,\"active\":" + active + "}}");
    }

    @Test
    void newUserIsCopiedLocally() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        when(recipients.findById(7L)).thenReturn(Optional.empty());

        handler.handle(event("UserCreated", "2026-11-21T10:00:00Z", true));

        ArgumentCaptor<Recipient> saved = ArgumentCaptor.forClass(Recipient.class);
        verify(recipients).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("sara@x.com");
        assertThat(saved.getValue().getFullName()).isEqualTo("Sara Idrissi");
        assertThat(saved.getValue().getRole()).isEqualTo("EMPLOYEE");
        assertThat(saved.getValue().isActive()).isTrue();
    }

    @Test
    void deactivationMarksTheRecipientInactive() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        Recipient existing = new Recipient(7L, "sara@x.com", "Sara Idrissi", "EMPLOYEE", true, Instant.parse("2026-11-21T09:00:00Z"));
        when(recipients.findById(7L)).thenReturn(Optional.of(existing));

        handler.handle(event("UserDeactivated", "2026-11-21T10:00:00Z", true));

        assertThat(existing.isActive()).isFalse();
    }

    @Test
    void staleEventDoesNotOverwriteNewerState() {
        when(idempotency.markProcessed(any(), any())).thenReturn(true);
        Recipient existing = new Recipient(7L, "nouveau@x.com", "Sara Idrissi", "MANAGER", true, Instant.parse("2026-11-21T12:00:00Z"));
        when(recipients.findById(7L)).thenReturn(Optional.of(existing));

        handler.handle(event("UserUpdated", "2026-11-21T10:00:00Z", true));

        assertThat(existing.getEmail()).isEqualTo("nouveau@x.com");
        assertThat(existing.getRole()).isEqualTo("MANAGER");
        verify(recipients, never()).save(any(Recipient.class));
    }

    @Test
    void duplicateEventIsIgnored() {
        when(idempotency.markProcessed(any(), any())).thenReturn(false);

        handler.handle(event("UserCreated", "2026-11-21T10:00:00Z", true));

        verifyNoInteractions(recipients);
    }
}
