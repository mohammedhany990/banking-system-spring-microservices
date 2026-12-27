package com.bankingsystem.user.admin;

import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.user.exception.ForbiddenOperationException;

/**
 * The gate every admin endpoint passes through. It reads the role from the token this service
 * verified itself, never from a header or a body field, so a customer token cannot reach an admin
 * action by claiming to be one.
 */
public final class AdminCaller {

    private AdminCaller() {
    }

    public static AuthenticatedCaller require() {
        AuthenticatedCaller caller = CallerContext.current();
        if (caller == null || !"ADMIN".equals(caller.role())) {
            throw new ForbiddenOperationException("Only administrators can do this");
        }
        return caller;
    }
}
