package com.bankingsystem.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;
import com.bankingsystem.notification.exception.InboxNotYoursException;
import com.bankingsystem.notification.helper.CallerIdentity;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

class InboxOwnershipTest {

    @AfterEach
    void clear() {
        CallerContext.clear();
    }

    @Test
    void readingSomeoneElsesInboxIsForbiddenRatherThanABadRequest() {
        CallerContext.set(new AuthenticatedCaller("journey", 9001L, 5L, "CUSTOMER"));

        ApiFailure refused = assertThrows(InboxNotYoursException.class, () -> CallerIdentity.requireOwner(6L));

        assertEquals(HttpStatus.FORBIDDEN, refused.getStatus());
        assertEquals("FORBIDDEN", refused.getCode());
    }

    @Test
    void theOwnerReadsTheirOwnInbox() {
        CallerContext.set(new AuthenticatedCaller("journey", 9001L, 5L, "CUSTOMER"));

        CallerIdentity.requireOwner(5L);
    }

    @Test
    void aCallerWithNoInboxOfTheirOwnIsForbidden() {
        CallerContext.set(new AuthenticatedCaller("service", null, null, "SERVICE"));

        ApiFailure refused = assertThrows(InboxNotYoursException.class, () -> CallerIdentity.requireOwner(5L));

        assertEquals(HttpStatus.FORBIDDEN, refused.getStatus());
    }
}
