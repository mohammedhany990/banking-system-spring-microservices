package com.bankingsystem.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.security.InternalCallToken;
import com.bankingsystem.transaction.client.AccountClient;
import com.bankingsystem.transaction.client.CustomerClient;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.AmountRequest;
import com.bankingsystem.transaction.dto.CustomerDto;
import com.bankingsystem.transaction.dto.WithdrawRequest;
import com.bankingsystem.transaction.repository.TransactionRepository;
import com.bankingsystem.transaction.service.LedgerService;
import com.bankingsystem.transaction.statement.StatementPdfService;
import com.bankingsystem.transaction.service.TransactionReservation;
import com.bankingsystem.transaction.service.TransactionService;
import com.bankingsystem.transaction.service.TransferConfirmationService;
import com.bankingsystem.transaction.service.TransferLimitService;

/**
 * A withdrawal the bank refused is kept as a record of the attempt, but it does not own the
 * request key: a customer whose withdrawal failed for want of funds, and who tries again once the
 * money is there, is making a new request, not repeating an old one.
 */
@DataJpaTest
class WithdrawalRetryTest {

    private static final Long ACCOUNT = 811L;
    private static final Long CUSTOMER = 9201L;
    private static final String KEY = "retry-after-refusal";

    @Autowired
    private TransactionRepository transactions;

    private AccountClient accounts;
    private TransactionService service;

    @BeforeEach
    void wire() {
        CallerContext.set(new AuthenticatedCaller("journey", 9001L, CUSTOMER, "CUSTOMER"));
        transactions.deleteAll();
        accounts = mock(AccountClient.class);
        when(accounts.getAccountById(ACCOUNT)).thenReturn(ok(account(new BigDecimal("10.00"))));
        CustomerClient customers = mock(CustomerClient.class);
        when(customers.getCustomerById(CUSTOMER)).thenReturn(ApiResponse.<CustomerDto>builder().success(true)
                .data(CustomerDto.builder().id(CUSTOMER).firstName("Journey").lastName("Tester")
                        .email("journey@example.com").build())
                .build());
        service = new TransactionService(transactions, accounts, customers, mock(NotificationClient.class),
                mock(TransferLimitService.class), mock(TransferConfirmationService.class),
                mock(StatementPdfService.class), mock(LedgerService.class),
                new InternalCallToken("a".repeat(40)),
                new TransactionReservation(transactions));
    }

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
    }

    @Test
    void aRefusedWithdrawalDoesNotClaimItsKeyForTheNextAttempt() {
        when(accounts.debit(eq(ACCOUNT), any(AmountRequest.class)))
                .thenThrow(new IllegalStateException("Insufficient balance"));

        RuntimeException refusedOnce = assertThrows(RuntimeException.class,
                () -> service.withdraw(withdrawal("50.00"), KEY));
        assertEquals("Insufficient balance", refusedOnce.getMessage(), refusedOnce.toString());
        verify(accounts, times(1)).debit(eq(ACCOUNT), any(AmountRequest.class));

        when(accounts.debit(eq(ACCOUNT), any(AmountRequest.class)))
                .thenReturn(ok(account(new BigDecimal("0.00"))));
        var retried = service.withdraw(withdrawal("50.00"), KEY);

        verify(accounts, times(2)).debit(eq(ACCOUNT), any(AmountRequest.class));
        assertEquals("COMPLETED", retried.getTransactionStatus());
    }

    private WithdrawRequest withdrawal(String amount) {
        return WithdrawRequest.builder()
                .accountId(ACCOUNT)
                .amount(new BigDecimal(amount))
                .description("Cash at the branch")
                .build();
    }

    private AccountDto account(BigDecimal balance) {
        return AccountDto.builder()
                .id(ACCOUNT)
                .customerId(CUSTOMER)
                .accountNumber("202600000811")
                .balance(balance)
                .accountType("CURRENT")
                .active(true)
                .build();
    }

    private <T> ApiResponse<T> ok(T data) {
        return ApiResponse.<T>builder().success(true).data(data).build();
    }
}
