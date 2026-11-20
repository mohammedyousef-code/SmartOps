package com.smartops.ticketservice.support;

import com.smartops.ticketservice.domain.Ticket;
import org.springframework.security.access.AccessDeniedException;

/** Règles d'accès aux tickets. */
public final class TicketAccess {

    private TicketAccess() {
    }

    public static boolean isCreator(Ticket t, CurrentUser u) {
        return t.getCreatedBy().equals(u.id());
    }

    public static boolean isAssignee(Ticket t, CurrentUser u) {
        return t.getAssignedTo() != null && t.getAssignedTo().equals(u.id());
    }

    /** Lecture : admin, manager, créateur ou technicien assigné. */
    public static boolean canView(Ticket t, CurrentUser u) {
        return u.isStaff() || isCreator(t, u) || isAssignee(t, u);
    }

    /** Participation (commentaires, pièces jointes) : admin, créateur ou technicien assigné. */
    public static boolean canContribute(Ticket t, CurrentUser u) {
        return u.isAdmin() || isCreator(t, u) || isAssignee(t, u);
    }

    public static void assertCanView(Ticket t, CurrentUser u) {
        if (!canView(t, u)) {
            throw new AccessDeniedException("Accès refusé à ce ticket");
        }
    }

    public static void assertCanContribute(Ticket t, CurrentUser u) {
        if (!canContribute(t, u)) {
            throw new AccessDeniedException("Vous ne pouvez pas participer à ce ticket");
        }
    }
}
