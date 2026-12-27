package com.bankingsystem.security;

/**
 * The verified caller for the request in flight, set by IdentityFilter and cleared when the
 * request ends.
 */
public final class CallerContext {

    private static final ThreadLocal<AuthenticatedCaller> CURRENT = new ThreadLocal<>();

    private CallerContext() {
    }

    public static void set(AuthenticatedCaller caller) {
        CURRENT.set(caller);
    }

    public static AuthenticatedCaller current() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
