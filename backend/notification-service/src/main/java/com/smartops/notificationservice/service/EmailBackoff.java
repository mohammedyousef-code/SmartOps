package com.smartops.notificationservice.service;

import java.time.Duration;
import java.util.Optional;

/** Politique de réessai des emails : 30 s, 2 min, 10 min, 30 min, puis abandon (statut FAILED). */
public final class EmailBackoff {

    public static final int MAX_ATTEMPTS = 5;

    private EmailBackoff() {
    }

    /** @param failedAttempts nombre total d'échecs déjà constatés (1 après le premier échec). */
    public static Optional<Duration> delayAfterFailedAttempt(int failedAttempts) {
        return switch (failedAttempts) {
            case 1 -> Optional.of(Duration.ofSeconds(30));
            case 2 -> Optional.of(Duration.ofMinutes(2));
            case 3 -> Optional.of(Duration.ofMinutes(10));
            case 4 -> Optional.of(Duration.ofMinutes(30));
            default -> Optional.empty();
        };
    }
}
