package com.bankingsystem.apigateway;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.bankingsystem.contract.ApiResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import reactor.core.publisher.Mono;

/**
 * A coarse ceiling on how fast one address may call the sign-in endpoints, so a run of guesses
 * costs the guesser before it costs the user service. It is not the lockout: the account and
 * network limits live in the user service, where the attempt can be tied to an account and
 * recorded. This one is here so a flood is turned away at the edge, before any service work.
 */
@Component
public class AuthRateLimitFilter implements GlobalFilter, Ordered {

    static final String CODE = "TOO_MANY_REQUESTS";
    private static final String AUTH_PREFIX = "/api/v1/auth/";

    /**
     * The endpoints that check a secret, which is what a flood of guesses costs.
     *
     * This is a list of endpoints and not the whole /auth prefix on purpose. The dashboard reads
     * /auth/me every time it opens, so counting that against the same ceiling turned a customer's
     * own page off: after a minute of ordinary use from one address, the profile call was refused
     * with 429 and the dashboard said it could not be loaded, while every service was healthy and
     * nothing was wrong with the account. A ceiling on guessing must not become a ceiling on
     * reading.
     */
    private static final Set<String> GUESSING_ENDPOINTS = Set.of(
            "register", "login", "refresh", "forgot-password", "reset-password",
            "verify-email", "verify-email/resend",
            "change-password", "totp/enable", "totp/disable");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final int requestsPerWindow;
    private final long windowNanos;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public AuthRateLimitFilter(
            @Value("${banking.auth-rate-limit.requests:100}") int requestsPerWindow,
            @Value("${banking.auth-rate-limit.window:PT1M}") Duration window) {
        this.requestsPerWindow = requestsPerWindow;
        this.windowNanos = window.toNanos();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        if (!checksASecret(request.getPath().value())) {
            return chain.filter(exchange);
        }
        String address = request.getHeaders().getFirst(ClientAddressFilter.CLIENT_IP);
        if (address == null) {
            return chain.filter(exchange);
        }
        if (count(address, System.nanoTime()) > requestsPerWindow) {
            return reject(exchange);
        }
        return chain.filter(exchange);
    }

    /** Whether this path is one where a caller presents a secret the bank has to check. */
    private boolean checksASecret(String path) {
        int at = path.indexOf(AUTH_PREFIX);
        if (at < 0) {
            return false;
        }
        return GUESSING_ENDPOINTS.contains(path.substring(at + AUTH_PREFIX.length()));
    }

    private long count(String address, long now) {
        Window window = windows.compute(address, (key, existing) -> existing == null || now - existing.startedAt >= windowNanos
                ? new Window(now, 1)
                : new Window(existing.startedAt, existing.requests + 1));
        if (windows.size() > 10_000) {
            windows.entrySet().removeIf(entry -> now - entry.getValue().startedAt >= windowNanos);
        }
        return window.requests;
    }

    private Mono<Void> reject(ServerWebExchange exchange) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body;
        try {
            body = MAPPER.writeValueAsBytes(ApiResponse.builder()
                    .success(false)
                    .code(CODE)
                    .message("Too many requests from this address. Try again in a minute.")
                    .build());
        } catch (JsonProcessingException e) {
            body = ("{\"success\":false,\"code\":\"" + CODE
                    + "\",\"message\":\"Too many requests from this address.\",\"data\":null,\"errors\":null}")
                    .getBytes(StandardCharsets.UTF_8);
        }
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }

    @Override
    public int getOrder() {
        return -110;
    }

    private record Window(long startedAt, int requests) {
    }
}
