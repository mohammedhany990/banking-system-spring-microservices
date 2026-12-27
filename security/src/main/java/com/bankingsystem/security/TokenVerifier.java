package com.bankingsystem.security;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.bankingsystem.contract.ServiceSecret;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Verifies the access token with the same secret the user service signs it with. Every service
 * does this itself; none of them take another service's word for who the caller is.
 */
@Component
public class TokenVerifier {

    private final SecretKey key;

    public TokenVerifier(@Value("${jwt.secret:}") String secret) {
        this.key = Keys.hmacShaKeyFor(
                ServiceSecret.require("JWT_SECRET", secret, 32).getBytes(StandardCharsets.UTF_8));
    }

    public AuthenticatedCaller verify(String token) {
        Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        return new AuthenticatedCaller(
                claims.getSubject(),
                number(claims.get("uid")),
                number(claims.get("cid")),
                claims.get("role") == null ? null : String.valueOf(claims.get("role")));
    }

    private static Long number(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.valueOf(text);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}
