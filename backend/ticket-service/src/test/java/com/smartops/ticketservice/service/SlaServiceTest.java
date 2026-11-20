package com.smartops.ticketservice.service;

import com.smartops.ticketservice.domain.Category;
import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.SlaPolicy;
import com.smartops.ticketservice.domain.Ticket;
import com.smartops.ticketservice.repository.SlaPolicyRepository;
import com.smartops.ticketservice.repository.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class SlaServiceTest {

    private static final Instant START = Instant.parse("2026-11-20T08:00:00Z");

    @Mock
    SlaPolicyRepository policies;
    @Mock
    TicketRepository tickets;
    @Mock
    OutboxService outbox;

    SlaService service;

    @BeforeEach
    void setUp() {
        service = new SlaService(policies, tickets, outbox);
        lenient().when(policies.findById(Priority.CRITICAL)).thenReturn(Optional.of(policy(Priority.CRITICAL, 15, 240, 80)));
        lenient().when(policies.findById(Priority.LOW)).thenReturn(Optional.of(policy(Priority.LOW, 480, 4320, 80)));
    }

    private static SlaPolicy policy(Priority priority, int response, int resolution, int warning) {
        SlaPolicy p = newInstance();
        ReflectionTestUtils.setField(p, "priority", priority);
        ReflectionTestUtils.setField(p, "responseMinutes", response);
        ReflectionTestUtils.setField(p, "resolutionMinutes", resolution);
        ReflectionTestUtils.setField(p, "warningThresholdPct", warning);
        return p;
    }

    private static SlaPolicy newInstance() {
        try {
            var constructor = SlaPolicy.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private Ticket ticket(Priority priority) {
        return new Ticket("Titre", "Description", new Category("NETWORK", "Réseau", null), 1L, priority, 10L, "emp@x.com");
    }

    @Test
    void criticalTicketGetsShortDeadlines() {
        Ticket t = ticket(Priority.CRITICAL);

        service.start(t, START);

        assertThat(t.getSlaResponseDue()).isEqualTo(START.plusSeconds(15 * 60));
        assertThat(t.getSlaResolutionDue()).isEqualTo(START.plusSeconds(240 * 60));
    }

    @Test
    void lowPriorityGetsLongerDeadlinesThanCritical() {
        Ticket critical = ticket(Priority.CRITICAL);
        Ticket low = ticket(Priority.LOW);

        service.start(critical, START);
        service.start(low, START);

        assertThat(low.getSlaResolutionDue()).isAfter(critical.getSlaResolutionDue());
        assertThat(low.getSlaResponseDue()).isAfter(critical.getSlaResponseDue());
    }

    @Test
    void resumeShiftsDeadlinesByThePauseDuration() {
        Ticket t = ticket(Priority.CRITICAL);
        service.start(t, START);
        Instant resolutionBefore = t.getSlaResolutionDue();
        Instant responseBefore = t.getSlaResponseDue();

        service.pause(t, START.plusSeconds(600));
        service.resume(t, START.plusSeconds(600 + 1800));   // 30 minutes de pause

        assertThat(t.getSlaPausedAt()).isNull();
        assertThat(t.getSlaResolutionDue()).isEqualTo(resolutionBefore.plusSeconds(1800));
        assertThat(t.getSlaResponseDue()).isEqualTo(responseBefore.plusSeconds(1800));
    }

    @Test
    void resumeWithoutPauseChangesNothing() {
        Ticket t = ticket(Priority.CRITICAL);
        service.start(t, START);
        Instant resolutionBefore = t.getSlaResolutionDue();

        service.resume(t, START.plusSeconds(3600));

        assertThat(t.getSlaResolutionDue()).isEqualTo(resolutionBefore);
    }

    @Test
    void restartResetsFirstResponseAndFlags() {
        Ticket t = ticket(Priority.CRITICAL);
        service.start(t, START);
        t.setFirstResponseAt(START.plusSeconds(60));
        t.setSlaBreached(true);
        t.setSlaWarningSent(true);

        service.start(t, START.plusSeconds(7200));

        assertThat(t.getFirstResponseAt()).isNull();
        assertThat(t.isSlaBreached()).isFalse();
        assertThat(t.isSlaWarningSent()).isFalse();
        assertThat(t.getSlaStartedAt()).isEqualTo(START.plusSeconds(7200));
    }
}
