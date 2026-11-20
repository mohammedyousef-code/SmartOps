package com.smartops.ticketservice.service;

import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.TicketStatus;
import com.smartops.ticketservice.dto.StatsResponse;
import com.smartops.ticketservice.repository.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Indicateurs de base pour les tableaux de bord (le reporting avancé viendra plus tard). */
@Service
public class StatsService {

    private final TicketRepository tickets;

    public StatsService(TicketRepository tickets) {
        this.tickets = tickets;
    }

    @Transactional(readOnly = true)
    public StatsResponse overview() {
        Map<String, Long> byStatus = toMap(tickets.countByStatus());
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
        long open = byStatus.getOrDefault(TicketStatus.OPEN.name(), 0L);
        long activeCritical = tickets.countByPriorityAndStatusNotIn(Priority.CRITICAL,
                List.of(TicketStatus.RESOLVED, TicketStatus.CLOSED));

        List<Object[]> resolutionTimes = tickets.resolutionTimes();
        Double averageMinutes = resolutionTimes.isEmpty() ? null
                : resolutionTimes.stream()
                        .mapToLong(row -> Duration.between((Instant) row[0], (Instant) row[1]).toMinutes())
                        .average().orElse(0);

        long resolved = tickets.countResolved();
        Double compliance = resolved == 0 ? null : 100.0 * tickets.countResolvedWithinSla() / resolved;

        return new StatsResponse(total, open, activeCritical, resolved, byStatus,
                toMap(tickets.countByPriority()), toMap(tickets.countByCategory()),
                toMap(tickets.countByDepartment()),
                toMap(tickets.countActiveByAssignee(List.of(TicketStatus.ASSIGNED, TicketStatus.IN_PROGRESS,
                        TicketStatus.PENDING, TicketStatus.REOPENED))),
                averageMinutes, compliance);
    }

    private static Map<String, Long> toMap(List<Object[]> rows) {
        return rows.stream().collect(Collectors.toMap(
                row -> String.valueOf(row[0]),
                row -> ((Number) row[1]).longValue(),
                Long::sum,
                LinkedHashMap::new));
    }
}
