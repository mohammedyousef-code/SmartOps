package com.smartops.interventionservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smartops")
public record AppProperties(TicketService ticketService) {

    public record TicketService(String baseUrl) {
    }
}
