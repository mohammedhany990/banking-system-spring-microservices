package com.bankingsystem.transaction.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.security.InternalCall;
import com.bankingsystem.transaction.dto.WithdrawRequest;
import com.bankingsystem.transaction.exception.ForbiddenOperationException;
import com.bankingsystem.transaction.service.TransactionService;

class InternalTransactionControllerTest {

    private final TransactionService transactionService = mock(TransactionService.class);
    private final InternalTransactionController controller = new InternalTransactionController(transactionService);

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
    }

    @Test
    void aServiceCanUseTheInternalWithdrawalRouteForCardPayments() {
        CallerContext.set(new AuthenticatedCaller("service", null, null, InternalCall.ROLE));
        WithdrawRequest request = WithdrawRequest.builder()
                .accountId(10L)
                .amount(new BigDecimal("30.00"))
                .description("Card payment")
                .build();

        var response = controller.withdraw(request, "card-authorisation-key");

        assertEquals(200, response.getStatusCode().value());
        verify(transactionService).withdraw(request, "card-authorisation-key");
    }

    @Test
    void aCustomerCannotUseTheInternalWithdrawalRoute() {
        CallerContext.set(new AuthenticatedCaller("customer", 7L, 19L, "CUSTOMER"));

        assertThrows(ForbiddenOperationException.class, () -> controller.withdraw(
                WithdrawRequest.builder().accountId(10L).amount(new BigDecimal("1.00")).build(), "customer-key"));
    }
}
