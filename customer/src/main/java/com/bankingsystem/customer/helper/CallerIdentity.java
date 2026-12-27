package com.bankingsystem.customer.helper;

import com.bankingsystem.customer.exception.ForbiddenRequestException;
import com.bankingsystem.customer.exception.NotAuthenticatedException;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

/**
 * Who is acting, read from the token this service verified itself. Nothing here trusts a header.
 */
public final class CallerIdentity {

    private CallerIdentity() {
    }

    public static Long customerId() {
        AuthenticatedCaller caller = CallerContext.current();
        return caller == null ? null : caller.customerId();
    }

    public static String username() {
        AuthenticatedCaller caller = CallerContext.current();
        return caller == null ? null : caller.username();
    }

    public static boolean isAdmin() {
        AuthenticatedCaller caller = CallerContext.current();
        return caller != null && "ADMIN".equals(caller.role());
    }

    public static Long requireCustomer() {
        Long caller = customerId();
        if (caller == null) {
            throw new NotAuthenticatedException("Sign in to use this");
        }
        return caller;
    }

    public static void requireOwnership(Long ownerCustomerId) {
        if (isAdmin()) {
            return;
        }
        Long caller = customerId();
        if (caller == null || !caller.equals(ownerCustomerId)) {
            throw new ForbiddenRequestException("This request belongs to someone else");
        }
    }

    public static void requireAdmin() {
        if (!isAdmin()) {
            throw new ForbiddenRequestException("Only bank staff can decide a request");
        }
    }
}
