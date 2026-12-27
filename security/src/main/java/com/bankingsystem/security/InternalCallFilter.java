package com.bankingsystem.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Recognises the bank's own calls. It runs after IdentityFilter, so a real person's token always
 * wins: the internal identity is only taken when nothing else identified the caller. A wrong or
 * missing secret changes nothing, which leaves the request anonymous exactly as before.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 21)
public class InternalCallFilter extends OncePerRequestFilter {

    private final String expectedToken;

    public InternalCallFilter(@Value("${banking.internal-token:${INTERNAL_SERVICE_TOKEN:}}") String expectedToken) {
        this.expectedToken = expectedToken == null ? "" : expectedToken;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (CallerContext.current() == null && matches(request.getHeader(InternalCall.HEADER))) {
            CallerContext.set(new AuthenticatedCaller("service", null, null, InternalCall.ROLE));
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            CallerContext.clear();
        }
    }

    private boolean matches(String supplied) {
        if (expectedToken.isBlank() || !StringUtils.hasText(supplied)) {
            return false;
        }
        return MessageDigest.isEqual(expectedToken.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }
}
