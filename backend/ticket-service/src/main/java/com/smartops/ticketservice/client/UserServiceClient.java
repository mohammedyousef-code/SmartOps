package com.smartops.ticketservice.client;

import com.smartops.ticketservice.config.AppProperties;
import com.smartops.ticketservice.config.CorrelationIdFilter;
import com.smartops.ticketservice.exception.NotFoundException;
import com.smartops.ticketservice.exception.ServiceUnavailableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

/**
 * Appels synchrones vers le user-service : timeouts courts + circuit breaker.
 * Le JWT de l'appelant est transmis tel quel : le user-service applique lui-même ses règles d'accès.
 * Si le user-service est indisponible, seules les fonctions qui en dépendent (assignation) répondent 503 ;
 * la création et le suivi des tickets continuent de fonctionner.
 */
@Component
public class UserServiceClient {

    private static final Logger log = LoggerFactory.getLogger(UserServiceClient.class);

    private final RestClient restClient;
    private final CircuitBreaker circuitBreaker;

    public UserServiceClient(AppProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder()
                .baseUrl(properties.userService().baseUrl())
                .requestFactory(factory)
                .build();

        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(15))
                .permittedNumberOfCallsInHalfOpenState(2)
                // Les réponses 4xx (404, 403...) sont des réponses métier, pas des pannes
                .ignoreExceptions(HttpClientErrorException.class)
                .build();
        this.circuitBreaker = CircuitBreaker.of("user-service", config);
        this.circuitBreaker.getEventPublisher().onStateTransition(
                e -> log.warn("Circuit breaker user-service : {}", e.getStateTransition()));
    }

    public TechnicianInfo getTechnician(Long userId, String bearerToken) {
        return call(() -> restClient.get()
                .uri("/technicians/{id}", userId)
                .headers(h -> addHeaders(h, bearerToken))
                .retrieve()
                .body(TechnicianInfo.class));
    }

    public List<TechnicianInfo> listTechnicians(String bearerToken) {
        return call(() -> restClient.get()
                .uri("/technicians")
                .headers(h -> addHeaders(h, bearerToken))
                .retrieve()
                .body(new ParameterizedTypeReference<List<TechnicianInfo>>() { }));
    }

    private <T> T call(Supplier<T> request) {
        try {
            return circuitBreaker.executeSupplier(request);
        } catch (CallNotPermittedException e) {
            throw new ServiceUnavailableException("Le service utilisateurs est temporairement indisponible");
        } catch (HttpClientErrorException.NotFound e) {
            throw new NotFoundException("Technicien introuvable");
        } catch (HttpClientErrorException.Forbidden | HttpClientErrorException.Unauthorized e) {
            throw new AccessDeniedException("Le service utilisateurs a refusé l'accès");
        } catch (RestClientException e) {
            log.warn("Appel au user-service en échec : {}", e.toString());
            throw new ServiceUnavailableException("Le service utilisateurs est temporairement indisponible");
        }
    }

    private static void addHeaders(HttpHeaders headers, String bearerToken) {
        headers.setBearerAuth(bearerToken);
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        if (correlationId != null) {
            headers.set(CorrelationIdFilter.HEADER, correlationId);
        }
    }
}
