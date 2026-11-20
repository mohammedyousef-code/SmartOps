package com.smartops.ticketservice.dto;

import com.smartops.ticketservice.domain.Priority;
import com.smartops.ticketservice.domain.SlaPolicy;

public record SlaPolicyResponse(Priority priority, int responseMinutes, int resolutionMinutes,
                                int warningThresholdPct) {

    public static SlaPolicyResponse from(SlaPolicy p) {
        return new SlaPolicyResponse(p.getPriority(), p.getResponseMinutes(), p.getResolutionMinutes(),
                p.getWarningThresholdPct());
    }
}
