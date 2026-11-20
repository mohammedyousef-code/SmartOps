package com.smartops.ticketservice.client;

import java.util.List;

/** Vue d'un technicien telle que renvoyée par le user-service (GET /technicians). */
public record TechnicianInfo(Long userId, String email, String firstName, String lastName, Long departmentId,
                             String availability, int maxConcurrentTickets, List<String> skills) {
}
