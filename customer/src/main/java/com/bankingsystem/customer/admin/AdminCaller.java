package com.bankingsystem.customer.admin;

import com.bankingsystem.customer.exception.ForbiddenOperationException;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

/**
 * The gate every admin endpoint in this service passes through. It reads the role from the token
 * this service verified itself, never from a header or a body field.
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
