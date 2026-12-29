package com.bankingsystem.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.WorldPolicy;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 22)
public class SessionWorldFilter extends OncePerRequestFilter {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        AuthenticatedCaller caller = CallerContext.current();
        if (caller != null && WorldPolicy.refuses(caller.role(), request.getRequestURI())) {
            refuse(response, caller.role());
            return;
        }
        filterChain.doFilter(request, response);
    }

    private void refuse(HttpServletResponse response, String role) throws IOException {
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(MAPPER.writeValueAsString(
                ApiResponse.failed(WorldPolicy.refusalCode(role), WorldPolicy.refusalMessage(role))));
    }
}
