package com.smartops.apigateway.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.GatewayFilterSpec;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RouteConfig {

    @Bean
    public RouteLocator routes(RouteLocatorBuilder builder, GatewayProperties properties,
                               @Qualifier("authRateLimiter") RedisRateLimiter authLimiter,
                               @Qualifier("apiRateLimiter") RedisRateLimiter apiLimiter,
                               KeyResolver ipKeyResolver) {
        GatewayProperties.Services services = properties.services();
        return builder.routes()
                // Connexion : limite stricte (déclarée AVANT la route générale du user-service)
                .route("auth-public", r -> r
                        .path("/auth/login", "/auth/refresh", "/auth/logout", "/auth/password-reset/**")
                        .filters(f -> protect(f, "user-service", authLimiter, ipKeyResolver))
                        .uri(services.userUrl()))
                .route("user-service", r -> r
                        .path("/auth/**", "/users/**", "/departments/**", "/skills/**", "/technicians/**")
                        .filters(f -> protect(f, "user-service", apiLimiter, ipKeyResolver))
                        .uri(services.userUrl()))
                .route("ticket-service", r -> r
                        .path("/tickets/**", "/categories/**", "/sla-policies/**", "/stats/**")
                        .filters(f -> protect(f, "ticket-service", apiLimiter, ipKeyResolver))
                        .uri(services.ticketUrl()))
                .route("intervention-service", r -> r
                        .path("/interventions/**")
                        .filters(f -> protect(f, "intervention-service", apiLimiter, ipKeyResolver))
                        .uri(services.interventionUrl()))
                // Services des phases suivantes : déjà routés, répondent 503 tant qu'ils n'existent pas
                .route("notification-service", r -> r
                        .path("/notifications/**")
                        .filters(f -> protect(f, "notification-service", apiLimiter, ipKeyResolver))
                        .uri(services.notificationUrl()))
                .route("audit-service", r -> r
                        .path("/audit-logs/**")
                        .filters(f -> protect(f, "audit-service", apiLimiter, ipKeyResolver))
                        .uri(services.auditUrl()))
                .route("ai-service", r -> r
                        .path("/ai/**", "/documents/**")
                        .filters(f -> protect(f, "ai-service", apiLimiter, ipKeyResolver))
                        .uri(services.aiUrl()))
                .build();
    }

    private static GatewayFilterSpec protect(GatewayFilterSpec filters, String serviceName,
                                             RedisRateLimiter limiter, KeyResolver keyResolver) {
        return filters
                .requestRateLimiter(config -> config.setRateLimiter(limiter).setKeyResolver(keyResolver))
                .circuitBreaker(config -> config.setName(serviceName)
                        .setFallbackUri("forward:/fallback/" + serviceName));
    }
}
