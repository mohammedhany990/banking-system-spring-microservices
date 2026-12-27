package com.bankingsystem.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The secret one service presents to another when it calls on the bank's own business, with no
 * customer behind it.
 *
 * A service that starts without it can neither make nor accept those calls, and the failure would
 * show up later as a 403 that looks like a bug in whoever called. So it refuses to start instead,
 * and says which variable is missing.
 */
@Component
public class InternalCallToken {

    private final String value;

    public InternalCallToken(@Value("${banking.internal-token:${INTERNAL_SERVICE_TOKEN:}}") String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("INTERNAL_SERVICE_TOKEN is not set. Every service needs it to "
                    + "call another on the bank's own business, such as registration or a scheduled standing "
                    + "order. Set it in the environment, or in .env for docker compose.");
        }
        this.value = value;
    }

    public String value() {
        return value;
    }

    /** Whether a supplied header value is the bank's own credential. */
    public boolean matches(String supplied) {
        if (supplied == null || supplied.isBlank()) {
            return false;
        }
        return java.security.MessageDigest.isEqual(
                value.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                supplied.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
