package com.bankingsystem.apigateway;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;

import com.bankingsystem.contract.ApiResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import reactor.core.publisher.Mono;

/**
 * Verifies the token on every call the gateway carries, and lets through only the calls
 * that exist to be made without one.
 *
 * A public path is matched exactly. Matching a public path by prefix would mean that
 * /api/v1/auth/login also opens /api/v1/auth/login-history, so a route added next to a
 * public one would be public without anyone deciding that. The only family of paths that is
 * open is the two actuator endpoints a health check needs; the API documentation and the
 * metrics scrape are the gateway's own decision, taken in EdgeExposureFilter, which marks the
 * exchange when a local run has switched them on.
 */
@Component
public class JwtAuthFilter implements GlobalFilter, Ordered {

    static final String CODE_MISSING_TOKEN = "MISSING_TOKEN";
    static final String CODE_INVALID_TOKEN = "INVALID_TOKEN";

    private static final Set<String> OPEN_PATHS = Set.of(
            "/user-service/api/v1/auth/register",
            "/user-service/api/v1/auth/login",
            "/user-service/api/v1/auth/refresh",
            "/user-service/api/v1/auth/forgot-password",
            "/user-service/api/v1/auth/reset-password",
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password");

    private static final List<String> OPEN_PATTERNS = List.of(
            "/**/actuator/health",
            "/**/actuator/info");

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final SecretKey key;

    public JwtAuthFilter(
            @Value("${jwt.secret:}") String secret,
            @Value("${banking.dev-mode:false}") boolean devMode) {
        String effective = secret == null ? "" : secret;
        if (effective.length() < 32) {
            if (!devMode) {
                throw new IllegalStateException(
                        "JWT_SECRET must be set and at least 32 characters. Set BANKING_DEV_MODE=true only for local development.");
            }
            effective = "banking-dev-mode-insecure-secret-key-0123456789abcdef";
        }
        this.key = Keys.hmacShaKeyFor(effective.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // First thing, on every call including the open ones: nothing arriving from outside may
        // claim to be the bank itself.
        ServerWebExchange inbound = exchange.mutate()
                .request(exchange.getRequest().mutate()
                        .headers(headers -> headers.remove("X-Internal-Service-Token"))
                        .build())
                .build();

        String path = inbound.getRequest().getPath().value();
        if (isOpen(path) || isDeveloperEndpoint(exchange) || inbound.getRequest().getMethod() == HttpMethod.OPTIONS) {
            return chain.filter(inbound);
        }

        String authHeader = inbound.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return reject(inbound, CODE_MISSING_TOKEN, "Missing bearer token");
        }

        Claims claims;
        try {
            claims = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(authHeader.substring(7)).getPayload();
        } catch (Exception e) {
            return reject(inbound, CODE_INVALID_TOKEN, "Invalid or expired token");
        }

        ServerHttpRequest mutated = inbound.getRequest().mutate()
                .headers(headers -> {
                    headers.remove("X-User-Name");
                    headers.remove("X-User-Id");
                    headers.remove("X-Customer-Id");
                    headers.remove("X-User-Role");
                })
                .build();

        return chain.filter(inbound.mutate().request(mutated).build());
    }

    private static boolean isDeveloperEndpoint(ServerWebExchange exchange) {
        return Boolean.TRUE.equals(exchange.getAttribute(EdgeExposureFilter.DEVELOPER_ENDPOINT));
    }

    static boolean isOpen(String path) {
        if (OPEN_PATHS.contains(path)) {
            return true;
        }
        return OPEN_PATTERNS.stream().anyMatch(pattern -> MATCHER.match(pattern, path));
    }

    private Mono<Void> reject(ServerWebExchange exchange, String code, String message) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body;
        try {
            body = MAPPER.writeValueAsBytes(ApiResponse.builder().success(false).code(code).message(message).build());
        } catch (JsonProcessingException e) {
            body = ("{\"success\":false,\"code\":\"" + code + "\",\"message\":\"" + message
                    + "\",\"data\":null,\"errors\":null}").getBytes(StandardCharsets.UTF_8);
        }
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
