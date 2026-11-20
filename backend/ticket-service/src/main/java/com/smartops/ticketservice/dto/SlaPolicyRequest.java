package com.smartops.ticketservice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record SlaPolicyRequest(
        @NotNull @Min(1) @Max(100000) Integer responseMinutes,
        @NotNull @Min(1) @Max(1000000) Integer resolutionMinutes,
        @NotNull @Min(50) @Max(99) Integer warningThresholdPct) {
}
