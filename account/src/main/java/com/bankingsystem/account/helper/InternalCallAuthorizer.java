package com.bankingsystem.account.helper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.bankingsystem.account.exception.ForbiddenOperationException;
import com.bankingsystem.security.InternalCallToken;

/**
 * Guards the lookups that exist for the bank's own services rather than for a person. The
 * secret is the one every service already holds and the gateway removes from anything arriving
 * from outside, so a customer cannot borrow the bank's identity by sending the header.
 *
 * The header is checked here rather than through the caller the filter publishes: a service
 * call also carries the person's token, and a person's token would otherwise make the call look
 * like that person's.
 */
@Component
public class InternalCallAuthorizer {

    private final String expectedToken;

    public InternalCallAuthorizer(InternalCallToken internalCallToken) {
        this.expectedToken = internalCallToken.value();
    }

    public void requireInternalCall(String suppliedToken) {
        if (!StringUtils.hasText(suppliedToken) || !matches(suppliedToken)) {
            throw new ForbiddenOperationException("This lookup is only for the bank's own services");
        }
    }

    public boolean isInternalCall(String suppliedToken) {
        return StringUtils.hasText(suppliedToken) && matches(suppliedToken);
    }

    private boolean matches(String supplied) {
        return MessageDigest.isEqual(expectedToken.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }
}
