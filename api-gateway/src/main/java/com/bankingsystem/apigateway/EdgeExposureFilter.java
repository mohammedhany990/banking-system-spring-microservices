package com.bankingsystem.apigateway;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import com.bankingsystem.contract.ApiResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import reactor.core.publisher.Mono;

/**
 * Keeps the developer endpoints off the public edge.
 *
 * The API documentation and the metrics scrape describe the inside of the bank: every route,
 * every field, every counter. They are worth having while someone develops, and worth nothing to
 * an anonymous caller, so the gateway answers 404 for them unless a local run switches them on.
 * 404 rather than 403 because a scanner should not learn that there is a door there at all.
 *
 * A switched-on path is marked on the exchange, which is what tells the token filter to carry it
 * without a token: Swagger UI is opened by a browser navigation, and a browser cannot send an
 * Authorization header for the page itself.
 */
@Component
public class EdgeExposureFilter implements WebFilter, Ordered {

    static final String DEVELOPER_ENDPOINT = "banking.developer-endpoint";

    static final String CODE_DISABLED = "EDGE_ENDPOINT_DISABLED";

    private static final List<String> DOCS_PATTERNS = List.of(
            "/v3/api-docs",
            "/**/v3/api-docs",
            "/**/v3/api-docs/**",
            "/**/swagger-ui.html",
            "/**/swagger-ui/**");

    private static final List<String> METRICS_PATTERNS = List.of(
            "/actuator/prometheus",
            "/**/actuator/prometheus");

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final boolean docsEnabled;

    private final boolean metricsEnabled;

    public EdgeExposureFilter(
            @Value("${banking.edge.docs-enabled:${BANKING_DOCS_ENABLED:false}}") boolean docsEnabled,
            @Value("${banking.edge.metrics-enabled:${BANKING_METRICS_ENABLED:false}}") boolean metricsEnabled) {
        this.docsEnabled = docsEnabled;
        this.metricsEnabled = metricsEnabled;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        if (matches(DOCS_PATTERNS, path)) {
            return docsEnabled ? open(exchange, chain) : refuse(exchange);
        }
        if (matches(METRICS_PATTERNS, path)) {
            return metricsEnabled ? open(exchange, chain) : refuse(exchange);
        }
        return chain.filter(exchange);
    }

    private static boolean matches(List<String> patterns, String path) {
        return patterns.stream().anyMatch(pattern -> MATCHER.match(pattern, path));
    }

    private static Mono<Void> open(ServerWebExchange exchange, WebFilterChain chain) {
        exchange.getAttributes().put(DEVELOPER_ENDPOINT, Boolean.TRUE);
        return chain.filter(exchange);
    }

    private static Mono<Void> refuse(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.NOT_FOUND);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body;
        try {
            body = MAPPER.writeValueAsBytes(ApiResponse.builder()
                    .success(false)
                    .code(CODE_DISABLED)
                    .message("Not found")
                    .build());
        } catch (JsonProcessingException e) {
            body = ("{\"success\":false,\"code\":\"" + CODE_DISABLED + "\",\"message\":\"Not found\","
                    + "\"data\":null,\"errors\":null}").getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buffer = response.bufferFactory().wrap(body);
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }
}
