package com.smartops.apigateway.config;

import java.net.InetSocketAddress;
import java.util.Optional;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import reactor.core.publisher.Mono;

/**
 * Limitation de débit dans Redis (jetons). En cas d'indisponibilité de Redis, la gateway laisse passer les requêtes
 * plutôt que de bloquer toute la plateforme.
 */
@Configuration
public class RateLimitConfig {

    /** Routes de connexion : 1 requête/s en régime établi, rafale de 5 (frein au brute force). */
    @Bean
    public RedisRateLimiter authRateLimiter() {
        return new RedisRateLimiter(1, 5, 1);
    }

    /** API générale : 50 requêtes/s, rafale de 100, par adresse IP. */
    @Bean
    @Primary
    public RedisRateLimiter apiRateLimiter() {
        return new RedisRateLimiter(50, 100, 1);
    }

    @Bean
    public KeyResolver ipKeyResolver() {
        return exchange -> Mono.just(Optional.ofNullable(exchange.getRequest().getRemoteAddress())
                .map(InetSocketAddress::getAddress)
                .map(address -> address.getHostAddress())
                .orElse("unknown"));
    }
}
