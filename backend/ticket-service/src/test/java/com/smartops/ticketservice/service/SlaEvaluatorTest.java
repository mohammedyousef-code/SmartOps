package com.smartops.ticketservice.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

class SlaEvaluatorTest {

    private static final Instant START = Instant.parse("2026-11-20T08:00:00Z");
    private static final Instant RESPONSE_DUE = START.plus(15, ChronoUnit.MINUTES);
    private static final Instant RESOLUTION_DUE = START.plus(240, ChronoUnit.MINUTES);

    private SlaEvaluator.Result evaluate(long minutesAfterStart, Instant firstResponse, boolean warningSent) {
        return SlaEvaluator.evaluate(START, RESPONSE_DUE, RESOLUTION_DUE, firstResponse, warningSent, 80,
                START.plus(minutesAfterStart, ChronoUnit.MINUTES));
    }

    @Test
    void okBeforeAnyDeadline() {
        assertThat(evaluate(10, null, false)).isEqualTo(SlaEvaluator.Result.OK);
    }

    @Test
    void responseBreachedWhenNobodyRespondedInTime() {
        assertThat(evaluate(20, null, false)).isEqualTo(SlaEvaluator.Result.RESPONSE_BREACHED);
    }

    @Test
    void noResponseBreachOnceSomeoneResponded() {
        assertThat(evaluate(20, START.plus(5, ChronoUnit.MINUTES), false)).isEqualTo(SlaEvaluator.Result.OK);
    }

    @Test
    void warningAtEightyPercentOfResolutionWindow() {
        Instant responded = START.plus(5, ChronoUnit.MINUTES);
        assertThat(evaluate(190, responded, false)).isEqualTo(SlaEvaluator.Result.OK);
        assertThat(evaluate(200, responded, false)).isEqualTo(SlaEvaluator.Result.WARNING);
    }

    @Test
    void warningIsNotRepeated() {
        assertThat(evaluate(200, START.plus(5, ChronoUnit.MINUTES), true)).isEqualTo(SlaEvaluator.Result.OK);
    }

    @Test
    void resolutionBreachedAfterDeadline() {
        assertThat(evaluate(241, START.plus(5, ChronoUnit.MINUTES), true))
                .isEqualTo(SlaEvaluator.Result.RESOLUTION_BREACHED);
    }
}
