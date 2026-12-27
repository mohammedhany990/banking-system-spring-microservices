package com.bankingsystem.customer.helper;

import com.bankingsystem.customer.exception.ForbiddenRequestException;
import com.bankingsystem.customer.exception.NotAuthenticatedException;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.security.InternalCall;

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

    /** The call is the bank's own work: a scheduled run, or a service acting on registration. */
    public static boolean isService() {
        AuthenticatedCaller caller = CallerContext.current();
        return caller != null && InternalCall.ROLE.equals(caller.role());
    }

    /**
     * Endpoints that exist for the bank itself rather than for a customer: the user service
     * creates and reads customers during registration and sign-in, and staff manage them.
     */
    public static void requireBankWork() {
        if (!isService() && !isAdmin()) {
            throw new ForbiddenRequestException("This is not something a customer can do");
        }
    }

    /** A customer's own record, or the bank's own work. */
    public static void requireSelfOrBankWork(Long ownerCustomerId) {
        if (isService() || isAdmin()) {
            return;
        }
        Long caller = customerId();
        if (caller == null) {
            throw new NotAuthenticatedException("Sign in to use this");
        }
        if (!caller.equals(ownerCustomerId)) {
            throw new ForbiddenRequestException("This record belongs to someone else");
        }
    }

    public static void requireAdmin() {
        if (!isAdmin()) {
            throw new ForbiddenRequestException("Only bank staff can decide a request");
        }
    }
}
