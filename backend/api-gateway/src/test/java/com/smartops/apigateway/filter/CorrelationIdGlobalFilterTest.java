package com.smartops.apigateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationIdGlobalFilterTest {

    private final CorrelationIdGlobalFilter filter = new CorrelationIdGlobalFilter();

    /** Exécute le filtre, renvoie l'échange vu par le service aval et déclenche l'envoi de la réponse. */
    private ServerWebExchange run(MockServerWebExchange exchange) {
        AtomicReference<ServerWebExchange> downstream = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            downstream.set(ex);
            return Mono.empty();
        };
        filter.filter(exchange, chain).block();
        exchange.getResponse().setComplete().block();   // déclenche beforeCommit
        return downstream.get();
    }

    @Test
    void generatesAnIdWhenMissingAndReturnsItToTheClient() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/tickets").build());

        ServerWebExchange downstream = run(exchange);

        String forwarded = downstream.getRequest().getHeaders().getFirst("X-Correlation-Id");
        assertThat(forwarded).isNotBlank();
        assertThat(UUID.fromString(forwarded)).isNotNull();
        assertThat(exchange.getResponse().getHeaders().getFirst("X-Correlation-Id")).isEqualTo(forwarded);
    }

    @Test
    void keepsAValidIncomingId() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/tickets").header("X-Correlation-Id", "abc-12345-xyz").build());

        ServerWebExchange downstream = run(exchange);

        assertThat(downstream.getRequest().getHeaders().getFirst("X-Correlation-Id")).isEqualTo("abc-12345-xyz");
        assertThat(exchange.getResponse().getHeaders().get("X-Correlation-Id")).containsExactly("abc-12345-xyz");
    }

    @Test
    void replacesAnInvalidIncomingIdToPreventLogInjection() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/tickets").header("X-Correlation-Id", "bad id\nINJECTED").build());

        ServerWebExchange downstream = run(exchange);

        String forwarded = downstream.getRequest().getHeaders().getFirst("X-Correlation-Id");
        assertThat(forwarded).doesNotContain("INJECTED").doesNotContain("\n");
        assertThat(UUID.fromString(forwarded)).isNotNull();
    }
}
