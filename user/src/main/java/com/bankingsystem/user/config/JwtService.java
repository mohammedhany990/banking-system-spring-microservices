package com.bankingsystem.user.config;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.bankingsystem.user.entity.User;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@Component
public class JwtService {

    private final SecretKey key;
    private final long accessTokenMs;

    public JwtService(
            @Value("${jwt.secret:}") String secret,
            @Value("${jwt.access-token-ms:900000}") long accessTokenMs,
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
        this.accessTokenMs = accessTokenMs;
    }

    public String generateAccessToken(User user, Long sessionId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(user.getUsername())
                .claim("uid", user.getId())
                .claim("cid", user.getCustomerId())
                .claim("role", user.getRole().name())
                .claim("sid", sessionId)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(accessTokenMs)))
                .signWith(key)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public long getAccessTokenMs() {
        return accessTokenMs;
    }
}
