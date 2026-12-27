package com.bankingsystem.transaction.helper;

import com.bankingsystem.transaction.exception.ForbiddenOperationException;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.security.InternalCall;

/**
 * Who is acting, read from the token this service verified. Nothing here reads a request
 * header, because a header is only as trustworthy as the client that sent it.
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

    public static void requireOwnership(Long ownerCustomerId) {
        if (isAdmin()) {
            return;
        }
        Long caller = customerId();
        if (caller == null || !caller.equals(ownerCustomerId)) {
            throw new ForbiddenOperationException("You do not have access to this account");
        }
    }

    /** The customer the caller acts for, or a failure when there is none. */
    public static Long requireCustomerId() {
        Long caller = customerId();
        if (caller == null && !isAdmin()) {
            throw new ForbiddenOperationException("Caller identity is required");
        }
        return caller;
    }

    public static boolean isService() {
        AuthenticatedCaller caller = CallerContext.current();
        return caller != null && InternalCall.ROLE.equals(caller.role());
    }

    public static void requireBankWork() {
        if (!isService() && !isAdmin()) {
            throw new ForbiddenOperationException("This is the bank's own work, not something a customer can do");
        }
    }

    public static void requireAdmin() {
        if (!isAdmin()) {
            throw new ForbiddenOperationException("Only administrators can do this");
        }
    }
}
