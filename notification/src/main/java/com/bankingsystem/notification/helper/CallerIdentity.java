package com.bankingsystem.notification.helper;

import com.bankingsystem.notification.exception.InvalidNotificationException;
import com.bankingsystem.notification.exception.NotAuthenticatedException;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

/**
 * Who is acting, read from the token this service verified. An inbox belongs to one customer, so
 * the id in a URL is never what decides whose notifications come back.
 */
public final class CallerIdentity {

    private CallerIdentity() {
    }

    public static Long customerId() {
        AuthenticatedCaller caller = CallerContext.current();
        return caller == null ? null : caller.customerId();
    }

    public static boolean isAdmin() {
        AuthenticatedCaller caller = CallerContext.current();
        return caller != null && "ADMIN".equals(caller.role());
    }

    public static Long requireCustomerId() {
        Long caller = customerId();
        if (caller == null) {
            throw new NotAuthenticatedException();
        }
        return caller;
    }

    /** Reading or changing someone else's inbox is refused, for an administrator too. */
    public static void requireOwner(Long ownerCustomerId) {
        Long caller = customerId();
        if (caller == null || !caller.equals(ownerCustomerId)) {
            throw new InvalidNotificationException("That notification belongs to someone else");
        }
    }
}
