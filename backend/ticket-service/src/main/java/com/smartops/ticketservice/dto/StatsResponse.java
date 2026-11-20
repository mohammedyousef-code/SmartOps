package com.smartops.ticketservice.dto;

import java.util.Map;

public record StatsResponse(long total, long open, long activeCritical, long resolved,
                            Map<String, Long> byStatus, Map<String, Long> byPriority,
                            Map<String, Long> byCategory, Map<String, Long> byDepartment,
                            Map<String, Long> activeByTechnician,
                            Double averageResolutionMinutes, Double slaComplianceRate) {
}
