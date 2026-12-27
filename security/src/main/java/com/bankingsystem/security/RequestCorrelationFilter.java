package com.bankingsystem.security;

import java.io.IOException;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

/**
 * Gives every request an id and puts it where the log lines can see it.
 *
 * The browser starts the trace by sending a W3C traceparent header; this filter reads the trace
 * id out of it, or makes one when the caller did not, and puts the trace id and span id into the
 * logging context for the whole request. That is what turns one request into lines you can grep
 * across the gateway and every service it touched, and what lets a person quote an id when
 * something fails.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class RequestCorrelationFilter extends OncePerRequestFilter {

    static final String TRACE_ID = "traceId";
    static final String SPAN_ID = "spanId";
    static final String REQUEST_ID_HEADER = "X-Request-Id";
    static final String TRACEPARENT_HEADER = "traceparent";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String traceId = traceIdFrom(request.getHeader(TRACEPARENT_HEADER));
        String spanId = randomHex(8);
        MDC.put(TRACE_ID, traceId);
        MDC.put(SPAN_ID, spanId);
        response.setHeader(REQUEST_ID_HEADER, traceId);
        long startedAt = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long tookMillis = (System.nanoTime() - startedAt) / 1_000_000;
            log.info("{} {} -> {} in {} ms", request.getMethod(), request.getRequestURI(),
                    response.getStatus(), tookMillis);
            MDC.remove(TRACE_ID);
            MDC.remove(SPAN_ID);
        }
    }

    /** traceparent looks like 00-<32 hex trace id>-<16 hex parent id>-01. */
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
        UUID random = UUID.randomUUID();
        String hex = random.toString().replace("-", "");
        return hex.substring(0, bytes * 2);
    }
}
