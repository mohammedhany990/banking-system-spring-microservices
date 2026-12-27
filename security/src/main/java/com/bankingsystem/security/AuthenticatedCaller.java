package com.bankingsystem.security;

/**
 * Who is calling, taken from a token this service verified itself. Never built from a request
 * header: a header is whatever the caller typed.
 */
public record AuthenticatedCaller(String username, Long userId, Long customerId, String role) {
}
