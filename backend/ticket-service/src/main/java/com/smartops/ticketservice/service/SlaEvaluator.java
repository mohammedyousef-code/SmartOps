package com.smartops.ticketservice.service;

import java.time.Duration;
import java.time.Instant;

/** Évaluation pure (sans base de données) de l'état SLA d'un ticket. */
public final class SlaEvaluator {

    public enum Result { OK, WARNING, RESPONSE_BREACHED, RESOLUTION_BREACHED }

    private SlaEvaluator() {
    }

    public static Result evaluate(Instant slaStartedAt, Instant responseDue, Instant resolutionDue,
                                  Instant firstResponseAt, boolean warningAlreadySent, int warningPct, Instant now) {
        if (now.isAfter(resolutionDue)) {
            return Result.RESOLUTION_BREACHED;
        }
        if (firstResponseAt == null && now.isAfter(responseDue)) {
            return Result.RESPONSE_BREACHED;
        }
        if (!warningAlreadySent) {
            long total = Duration.between(slaStartedAt, resolutionDue).toMillis();
            long elapsed = Duration.between(slaStartedAt, now).toMillis();
            if (total > 0 && elapsed * 100 >= total * warningPct) {
                return Result.WARNING;
            }
        }
        return Result.OK;
    }
}
