package com.bankingsystem.loan.helper;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.bankingsystem.loan.exception.ForbiddenOperationException;

import jakarta.servlet.http.HttpServletRequest;

public final class CallerIdentity {

    private CallerIdentity() {
    }

    public static Long customerId() {
        String value = header("X-Customer-Id");
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static boolean isAdmin() {
        return "ADMIN".equals(header("X-User-Role"));
    }

    public static void requireOwnership(Long ownerCustomerId) {
        if (isAdmin()) {
            return;
        }
        Long caller = customerId();
        if (caller == null || !caller.equals(ownerCustomerId)) {
            throw new ForbiddenOperationException("You do not have access to this loan");
        }
    }

    public static void requireAdmin() {
        if (!isAdmin()) {
            throw new ForbiddenOperationException("Only administrators can perform this action");
        }
    }

    private static String header(String name) {
        var attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            HttpServletRequest request = servlet.getRequest();
            return request.getHeader(name);
        }
        return null;
    }
}
