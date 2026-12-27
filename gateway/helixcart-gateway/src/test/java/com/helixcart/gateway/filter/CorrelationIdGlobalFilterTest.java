package com.helixcart.gateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationIdGlobalFilterTest {

    private final CorrelationIdGlobalFilter filter = new CorrelationIdGlobalFilter();

    @Test
    void filter_withoutCorrelationId_generatesAndPropagatesHeader() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/products").build());
        AtomicReference<String> downstreamHeader = new AtomicReference<>();

        GatewayFilterChain chain = mutated -> {
            downstreamHeader.set(mutated.getRequest().getHeaders().getFirst(CorrelationIdGlobalFilter.CORRELATION_ID_HEADER));
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        String responseHeader = exchange.getResponse().getHeaders().getFirst(CorrelationIdGlobalFilter.CORRELATION_ID_HEADER);
        assertThat(downstreamHeader.get()).isNotBlank();
        assertThat(responseHeader).isEqualTo(downstreamHeader.get());
    }

    @Test
    void filter_withExistingCorrelationId_preservesHeader() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/orders")
                        .header(CorrelationIdGlobalFilter.CORRELATION_ID_HEADER, "req-abc-123")
                        .build());
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();

        GatewayFilterChain chain = mutated -> {
            captured.set(mutated);
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertThat(captured.get().getRequest().getHeaders().getFirst(CorrelationIdGlobalFilter.CORRELATION_ID_HEADER))
                .isEqualTo("req-abc-123");
        assertThat(exchange.getResponse().getHeaders().getFirst(CorrelationIdGlobalFilter.CORRELATION_ID_HEADER))
                .isEqualTo("req-abc-123");
    }
}
