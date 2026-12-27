package com.bankingsystem.apigateway;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;

/**
 * The gateway's half of request correlation: same header, same log context as the services
 * behind it, so one request reads as one id from the first hop to the last.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestCorrelationWebFilter implements WebFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestCorrelationWebFilter.class);

    static final String TRACE_ID = "traceId";
    static final String SPAN_ID = "spanId";
    static final String REQUEST_ID_HEADER = "X-Request-Id";
    static final String TRACEPARENT_HEADER = "traceparent";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String traceId = traceIdFrom(exchange.getRequest().getHeaders().getFirst(TRACEPARENT_HEADER));
        String spanId = randomHex(8);
        MDC.put(TRACE_ID, traceId);
        MDC.put(SPAN_ID, spanId);
        exchange.getResponse().getHeaders().set(REQUEST_ID_HEADER, traceId);
        ServerHttpRequest request = exchange.getRequest().mutate()
                .header(TRACEPARENT_HEADER, "00-" + traceId + "-" + spanId + "-01")
                .build();
        long startedAt = System.nanoTime();
        return chain.filter(exchange.mutate().request(request).build())
                .doFinally(signal -> {
                    long tookMillis = (System.nanoTime() - startedAt) / 1_000_000;
                    log.info("{} {} -> {} in {} ms", exchange.getRequest().getMethod(),
                            exchange.getRequest().getPath().value(),
                            exchange.getResponse().getStatusCode(), tookMillis);
                    MDC.remove(TRACE_ID);
                    MDC.remove(SPAN_ID);
                });
    }

    static String traceIdFrom(String traceparent) {
        if (traceparent != null) {
            String[] parts = traceparent.split("-");
            if (parts.length >= 3 && parts[1].matches("[0-9a-fA-F]{16,32}")) {
                return parts[1].toLowerCase();
            }
        }
        return randomHex(16);
    }

    private static String randomHex(int bytes) {
        String hex = UUID.randomUUID().toString().replace("-", "");
        return hex.substring(0, bytes * 2);
    }
}
