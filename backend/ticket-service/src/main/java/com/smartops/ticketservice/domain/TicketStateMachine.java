package com.smartops.ticketservice.domain;

import com.smartops.ticketservice.exception.ConflictException;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** Transitions de statut autorisées. Toute autre transition est refusée (409). */
public final class TicketStateMachine {

    private static final Map<TicketStatus, Set<TicketStatus>> ALLOWED = new EnumMap<>(TicketStatus.class);

    static {
        ALLOWED.put(TicketStatus.OPEN, EnumSet.of(TicketStatus.ASSIGNED, TicketStatus.CLOSED));
        ALLOWED.put(TicketStatus.ASSIGNED, EnumSet.of(TicketStatus.IN_PROGRESS, TicketStatus.OPEN));
        ALLOWED.put(TicketStatus.IN_PROGRESS, EnumSet.of(TicketStatus.PENDING, TicketStatus.RESOLVED));
        ALLOWED.put(TicketStatus.PENDING, EnumSet.of(TicketStatus.IN_PROGRESS));
        ALLOWED.put(TicketStatus.RESOLVED, EnumSet.of(TicketStatus.CLOSED, TicketStatus.REOPENED));
        ALLOWED.put(TicketStatus.REOPENED, EnumSet.of(TicketStatus.ASSIGNED, TicketStatus.IN_PROGRESS));
        ALLOWED.put(TicketStatus.CLOSED, EnumSet.noneOf(TicketStatus.class));
    }

    private TicketStateMachine() {
    }

    public static boolean canTransition(TicketStatus from, TicketStatus to) {
        return ALLOWED.get(from).contains(to);
    }

    public static void assertTransition(TicketStatus from, TicketStatus to) {
        if (!canTransition(from, to)) {
            throw new ConflictException("Transition interdite : " + from + " -> " + to);
        }
    }

    public static Set<TicketStatus> allowedFrom(TicketStatus from) {
        return Collections.unmodifiableSet(ALLOWED.get(from));
    }
}
