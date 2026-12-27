package com.bankingsystem.apigateway;

import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import reactor.core.publisher.Mono;

@Component
public class JwtAuthFilter implements GlobalFilter, Ordered {

    private static final List<String> OPEN_PREFIXES = List.of(
            "/user-service/api/v1/auth/register",
            "/user-service/api/v1/auth/login",
            "/user-service/api/v1/auth/forgot-password",
            "/user-service/api/v1/auth/reset-password",
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password");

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
        String path = exchange.getRequest().getPath().value();
        if (isOpen(path) || path.contains("/actuator/health") || path.contains("/v3/api-docs")
                || path.contains("/swagger-ui") || exchange.getRequest().getMethod() == org.springframework.http.HttpMethod.OPTIONS) {
            return chain.filter(exchange);
        }

        String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return reject(exchange, "Missing bearer token");
        }

        Claims claims;
        try {
            claims = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(authHeader.substring(7)).getPayload();
        } catch (Exception e) {
            return reject(exchange, "Invalid or expired token");
        }

        ServerHttpRequest mutated = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove("X-User-Name");
                    headers.remove("X-User-Id");
                    headers.remove("X-Customer-Id");
                    headers.remove("X-User-Role");
                    headers.add("X-User-Name", claims.getSubject());
                    Object uid = claims.get("uid");
                    Object cid = claims.get("cid");
                    Object role = claims.get("role");
                    if (uid != null) {
                        headers.add("X-User-Id", String.valueOf(uid));
                    }
                    if (cid != null) {
                        headers.add("X-Customer-Id", String.valueOf(cid));
                    }
                    if (role != null) {
                        headers.add("X-User-Role", String.valueOf(role));
                    }
                })
                .build();

        return chain.filter(exchange.mutate().request(mutated).build());
    }

    private boolean isOpen(String path) {
        return OPEN_PREFIXES.stream().anyMatch(path::startsWith);
    }

    private Mono<Void> reject(ServerWebExchange exchange, String message) {
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body = ("{\"success\":false,\"message\":\"" + message + "\"}").getBytes(StandardCharsets.UTF_8);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }

    @Override
    public int getOrder() {
        return -1;
    }
}
