package com.smartops.interventionservice.client;

import com.smartops.interventionservice.config.AppProperties;
import com.smartops.interventionservice.config.CorrelationIdFilter;
import com.smartops.interventionservice.exception.NotFoundException;
import com.smartops.interventionservice.exception.ServiceUnavailableException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * Appel synchrone au ticket-service (timeouts courts + circuit breaker) pour vérifier qu'un technicien
 * travaille bien sur un ticket qui lui est assigné. Le JWT de l'appelant est transmis tel quel.
 */
@Component
public class TicketServiceClient {

    private static final Logger log = LoggerFactory.getLogger(TicketServiceClient.class);

    private final RestClient restClient;
    private final CircuitBreaker circuitBreaker;

    public TicketServiceClient(AppProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.restClient = RestClient.builder()
                .baseUrl(properties.ticketService().baseUrl())
                .requestFactory(factory)
                .build();

        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(15))
                .permittedNumberOfCallsInHalfOpenState(2)
                .ignoreExceptions(HttpClientErrorException.class)
                .build();
        this.circuitBreaker = CircuitBreaker.of("ticket-service", config);
        this.circuitBreaker.getEventPublisher().onStateTransition(
                e -> log.warn("Circuit breaker ticket-service : {}", e.getStateTransition()));
    }

    public TicketInfo getTicket(Long ticketId, String bearerToken) {
        return call(() -> restClient.get()
                .uri("/tickets/{id}", ticketId)
                .headers(h -> addHeaders(h, bearerToken))
                .retrieve()
                .body(TicketInfo.class));
    }

    private <T> T call(Supplier<T> request) {
        try {
            return circuitBreaker.executeSupplier(request);
        } catch (CallNotPermittedException e) {
            throw new ServiceUnavailableException("Le service des tickets est temporairement indisponible");
        } catch (HttpClientErrorException.NotFound e) {
            throw new NotFoundException("Ticket introuvable");
        } catch (HttpClientErrorException.Forbidden | HttpClientErrorException.Unauthorized e) {
            throw new AccessDeniedException("Le service des tickets a refusé l'accès");
        } catch (RestClientException e) {
            log.warn("Appel au ticket-service en échec : {}", e.toString());
            throw new ServiceUnavailableException("Le service des tickets est temporairement indisponible");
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
