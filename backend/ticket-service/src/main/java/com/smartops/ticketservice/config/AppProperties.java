package com.smartops.ticketservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "smartops")
public record AppProperties(UserService userService, Storage storage, Tickets tickets) {

    public record UserService(String baseUrl) {
    }

    public record Storage(String localDir, long maxFileSizeBytes) {
    }

    public record Tickets(Duration autoCloseAfter) {
    }
}
