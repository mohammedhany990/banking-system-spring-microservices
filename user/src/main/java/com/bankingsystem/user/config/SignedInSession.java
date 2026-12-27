package com.bankingsystem.user.config;

/**
 * The session the request in flight was signed in with, taken from the verified access token.
 * The service asks this to answer "which of these devices is this one" without trusting a
 * header the caller could have written.
 */
public final class SignedInSession {

    private static final ThreadLocal<Long> CURRENT = new ThreadLocal<>();

    private SignedInSession() {
    }

    public static void set(Long sessionId) {
        CURRENT.set(sessionId);
    }

    public static Long current() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
