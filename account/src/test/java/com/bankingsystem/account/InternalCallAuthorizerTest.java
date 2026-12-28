package com.bankingsystem.account;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.bankingsystem.account.exception.ForbiddenOperationException;
import com.bankingsystem.account.helper.InternalCallAuthorizer;
import com.bankingsystem.security.InternalCallToken;

class InternalCallAuthorizerTest {

    private static final String SECRET = "internal-service-token-for-the-test-0123456789";

    private final InternalCallAuthorizer authorizer = new InternalCallAuthorizer(new InternalCallToken(SECRET));

    @Test
    void aCallWithNoSecretIsRefused() {
        ForbiddenOperationException refusal = assertThrows(ForbiddenOperationException.class,
                () -> authorizer.requireInternalCall(null));
        assertTrue(refusal.getStatus() == HttpStatus.FORBIDDEN);
    }

    @Test
    void aWrongSecretIsRefused() {
        assertThrows(ForbiddenOperationException.class,
                () -> authorizer.requireInternalCall("internal-service-token-for-the-test-0000000000"));
    }

    @Test
    void theBanksOwnSecretIsAccepted() {
        authorizer.requireInternalCall(SECRET);
        assertTrue(authorizer.isInternalCall(SECRET));
    }
}
