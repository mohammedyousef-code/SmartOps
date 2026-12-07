package com.smartops.apigateway.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.springframework.cloud.circuitbreaker.resilience4j.ReactiveResilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigBuilder;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class ResilienceConfig {

    /**
     * Un circuit breaker par service aval. Les pannes (connexion refusée, timeout) ouvrent le circuit après
     * 5 appels dont au moins 50 % en échec ; il se referme progressivement après 15 s. Les réponses 4xx/5xx d'un service
     * en vie ne comptent pas comme des pannes.
     *
     * Délai maximal : 10 s pour les services métier ; 40 s pour le service IA, car un appel au fournisseur LLM peut durer
     * plus de 10 s (timeout fournisseur 15 s + 1 nouvel essai). Sans cela, la gateway coupait l'appel et l'interface
     * affichait « service indisponible » alors que le service IA fonctionnait.
     */
    @Bean
    public Customizer<ReactiveResilience4JCircuitBreakerFactory> defaultCircuitBreaker() {
        return factory -> {
            factory.configureDefault(id -> new Resilience4JConfigBuilder(id)
                    .circuitBreakerConfig(circuitBreakerConfig())
                    .timeLimiterConfig(TimeLimiterConfig.custom().timeoutDuration(Duration.ofSeconds(10)).build())
                    .build());
            factory.configure(builder -> builder
                    .circuitBreakerConfig(circuitBreakerConfig())
                    .timeLimiterConfig(TimeLimiterConfig.custom().timeoutDuration(Duration.ofSeconds(40)).build()), "ai-service");
        };
    }

    private static CircuitBreakerConfig circuitBreakerConfig() {
        return CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(15))
                .permittedNumberOfCallsInHalfOpenState(3)
                .build();
    }
}
