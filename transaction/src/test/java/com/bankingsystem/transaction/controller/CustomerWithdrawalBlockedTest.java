package com.bankingsystem.transaction.controller;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.transaction.dto.WithdrawRequest;
import com.bankingsystem.transaction.exception.ForbiddenOperationException;
import com.bankingsystem.transaction.service.TransactionService;

class CustomerWithdrawalBlockedTest {

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
    }

    @Test
    void aCustomerCannotUseTheWithdrawalEndpoint() {
        CallerContext.set(new AuthenticatedCaller("customer", 7L, 19L, "CUSTOMER"));
        TransactionController controller = new TransactionController(mock(TransactionService.class), null, null, null);

        assertThrows(ForbiddenOperationException.class, () -> controller.withdraw(
                WithdrawRequest.builder().accountId(10L).amount(new java.math.BigDecimal("1.00")).build(), "customer-key"));
    }
}
