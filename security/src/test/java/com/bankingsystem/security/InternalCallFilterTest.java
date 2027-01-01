package com.bankingsystem.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.FilterChain;

/**
 * A service may speak for the bank only when it holds the secret, and a person's own token is
 * never replaced by it.
 */
class InternalCallFilterTest {

    private static final String SECRET = "the-bank's-own-secret-0123456789";

    @AfterEach
    void tearDown() {
        CallerContext.clear();
    }

    private AuthenticatedCaller callWith(InternalCallFilter filter, String suppliedToken) throws Exception {
        return callWith(filter, suppliedToken, "/api/v1/customers/1");
    }

    private AuthenticatedCaller callWith(InternalCallFilter filter, String suppliedToken, String path) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        if (suppliedToken != null) {
            request.addHeader(InternalCall.HEADER, suppliedToken);
        }
        AtomicReference<AuthenticatedCaller> seen = new AtomicReference<>();
        FilterChain chain = (req, res) -> seen.set(CallerContext.current());

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        return seen.get();
    }

    @Test
    void theSecretIdentifiesTheBank() throws Exception {
        AuthenticatedCaller caller = callWith(new InternalCallFilter(new InternalCallToken(SECRET)), SECRET);

        assertEquals(InternalCall.ROLE, caller.role());
        assertNull(caller.customerId());
    }

    @Test
    void aGuessedSecretIsIgnored() throws Exception {
        assertNull(callWith(new InternalCallFilter(new InternalCallToken(SECRET)), "a guess"));
    }

    @Test
    void noSecretAtAllIsIgnored() throws Exception {
        assertNull(callWith(new InternalCallFilter(new InternalCallToken(SECRET)), null));
    }

    @Test
    void aServiceRefusesToStartWithoutTheSecret() {
        assertThrows(IllegalStateException.class, () -> new InternalCallToken(""));
        assertThrows(IllegalStateException.class, () -> new InternalCallToken(null));
    }

    @Test
    void aValidSecretOnAnInternalPathIdentifiesTheBank() throws Exception {
        CallerContext.set(new AuthenticatedCaller("journey", 1L, 7L, "CUSTOMER"));

        AuthenticatedCaller caller = callWith(new InternalCallFilter(new InternalCallToken(SECRET)), SECRET,
                "/api/v1/internal/transactions/withdraw");

        assertEquals(InternalCall.ROLE, caller.role());
        assertNull(caller.customerId());
    }

    @Test
    void aPersonIsNeverTurnedIntoTheBankOnAnOrdinaryPath() throws Exception {
        CallerContext.set(new AuthenticatedCaller("journey", 1L, 7L, "CUSTOMER"));

        AuthenticatedCaller caller = callWith(new InternalCallFilter(new InternalCallToken(SECRET)), SECRET);

        assertEquals("CUSTOMER", caller.role());
        assertEquals(7L, caller.customerId());
    }
}
