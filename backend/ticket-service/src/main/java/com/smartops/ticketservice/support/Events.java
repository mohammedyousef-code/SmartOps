package com.smartops.ticketservice.support;

import com.smartops.ticketservice.domain.Ticket;

import java.util.LinkedHashMap;
import java.util.Map;

/** Construction des données d'événements (les Map.of refusent les valeurs null, pas ceux-ci). */
public final class Events {

    private Events() {
    }

    public static Map<String, Object> data(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    /** Instantané commun à tous les événements de ticket (utile aux consommateurs : notification, audit). */
    public static Map<String, Object> base(Ticket t) {
        return data(
                "ticketId", t.getId(),
                "reference", t.getReference(),
                "title", t.getTitle(),
                "category", t.getCategory().getCode(),
                "priority", t.getPriority().name(),
                "status", t.getStatus().name(),
                "departmentId", t.getDepartmentId(),
                "createdBy", t.getCreatedBy(),
                "createdByEmail", t.getCreatedByEmail(),
                "assignedTo", t.getAssignedTo());
    }
}
