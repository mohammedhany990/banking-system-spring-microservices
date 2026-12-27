package com.bankingsystem.admin.service;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

/**
 * The gate every admin endpoint in this service passes through: the role comes from the token
 * this service verified, never from a header or a body field.
 */
public final class AdminGate {

    private AdminGate() {
    }

    public static AuthenticatedCaller require() {
        AuthenticatedCaller caller = CallerContext.current();
        if (caller == null || !"ADMIN".equals(caller.role())) {
            throw new NotAnAdministrator();
        }
        return caller;
    }

    public static final class NotAnAdministrator extends ApiFailure {
        public NotAnAdministrator() {
            super(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only administrators can do this");
        }
    }
}
