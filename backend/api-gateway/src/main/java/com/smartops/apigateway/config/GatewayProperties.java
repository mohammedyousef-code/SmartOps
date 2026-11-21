package com.smartops.apigateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

import java.util.List;

@ConfigurationProperties(prefix = "smartops")
public record GatewayProperties(Jwt jwt, Cors cors, Services services) {

    public record Jwt(Resource publicKeyLocation, String issuer) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record Services(String userUrl, String ticketUrl, String interventionUrl,
                           String notificationUrl, String auditUrl, String aiUrl) {
    }
}
