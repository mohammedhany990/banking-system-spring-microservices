package com.bankingsystem.account.helper;

import com.bankingsystem.account.exception.ForbiddenOperationException;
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

    /** The call is the bank's own work, such as a scheduled standing order with nobody behind it. */
    public static boolean isService() {
        AuthenticatedCaller caller = CallerContext.current();
        return caller != null && InternalCall.ROLE.equals(caller.role());
    }

    public static void requireOwnership(Long ownerCustomerId) {
        if (isService()) {
            return;
        }
        Long caller = customerId();
        if (caller == null || !caller.equals(ownerCustomerId)) {
            throw new ForbiddenOperationException("You do not have access to this account");
        }
    }

    /**
     * The customer app opens an account for the person using it, and for nobody else. A staff
     * token carries no customer id, so it cannot pass here: staff act on an account through the
     * admin path, which has its own authorization and its own audit row.
     */
    public static void requireCustomerSelf(Long customerId) {
        Long caller = customerId();
        if (caller == null || !caller.equals(customerId)) {
            throw new ForbiddenOperationException("An account is opened for the customer who asked for it");
        }
    }

    public static void requireAdmin() {
        if (!isAdmin()) {
            throw new ForbiddenOperationException("Only administrators can do this");
        }
    }

    /** The bank's own work: a service acting for itself, or an operator working the console. */
    public static void requireBankWork() {
        if (!isService() && !isAdmin()) {
            throw new ForbiddenOperationException("This is the bank's own work, not something a customer can do");
        }
    }
}
