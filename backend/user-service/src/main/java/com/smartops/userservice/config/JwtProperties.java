package com.smartops.userservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "smartops.jwt")
public record JwtProperties(String keysDir, String issuer, Duration accessTokenTtl, Duration refreshTokenTtl) {
}
