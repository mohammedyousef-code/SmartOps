package com.smartops.notificationservice.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class EmailBackoffTest {

    @Test
    void waitsLongerAfterEachFailure() {
        assertThat(EmailBackoff.delayAfterFailedAttempt(1)).contains(Duration.ofSeconds(30));
        assertThat(EmailBackoff.delayAfterFailedAttempt(2)).contains(Duration.ofMinutes(2));
        assertThat(EmailBackoff.delayAfterFailedAttempt(3)).contains(Duration.ofMinutes(10));
        assertThat(EmailBackoff.delayAfterFailedAttempt(4)).contains(Duration.ofMinutes(30));
    }

    @Test
    void givesUpAfterTheFifthFailure() {
        assertThat(EmailBackoff.delayAfterFailedAttempt(EmailBackoff.MAX_ATTEMPTS)).isEmpty();
        assertThat(EmailBackoff.delayAfterFailedAttempt(9)).isEmpty();
    }
}
