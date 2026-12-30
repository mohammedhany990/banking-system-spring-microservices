package com.bankingsystem.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.CustomerDto;
import com.bankingsystem.transaction.dto.TellerDepositRequest;
import com.bankingsystem.transaction.entity.DepositSource;
import com.bankingsystem.transaction.entity.LedgerEntry;
import com.bankingsystem.transaction.entity.LedgerEntryKind;
import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.helper.BankMoney;
import com.bankingsystem.transaction.repository.LedgerEntryRepository;
import com.bankingsystem.transaction.repository.TransactionRepository;
import com.bankingsystem.transaction.service.LedgerService;
import com.bankingsystem.transaction.service.TellerDepositService;
import com.bankingsystem.transaction.service.TellerLedger;

/**
 * A teller deposit the bank refused keeps its record, but it does not keep the operator's request
 * key: the retry is a new attempt at the same deposit, and it has to be able to post. Without
 * that, a deposit that failed while the account service was unreachable is answered for ever
 * after with the refused row, and the customer's money never arrives.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class TellerDepositRetryTest {

    private static final Long ACCOUNT = 812L;
    private static final Long CUSTOMER = 9202L;
    private static final String KEY = "teller-retry-after-refusal";

    @Autowired
    private TransactionRepository transactions;

    private BankMoney money;
    private TellerDepositService service;

    @BeforeEach
    void wire() {
        CallerContext.set(new AuthenticatedCaller("teller", 9002L, null, "ADMIN"));
        transactions.deleteAll();
        money = mock(BankMoney.class);
        when(money.account(ACCOUNT)).thenReturn(account(new BigDecimal("0.00")));
        when(money.customer(CUSTOMER)).thenReturn(CustomerDto.builder()
                .id(CUSTOMER).firstName("Journey").lastName("Tester")
                .email("journey@example.com").build());
        LedgerService ledger = mock(LedgerService.class);
        when(ledger.post(any(), any(), any(), any(), any(), any()))
                .thenReturn(LedgerEntry.builder().id(1L).entryNumber("LE-1").kind(LedgerEntryKind.TELLER_DEPOSIT)
                        .build());
        service = new TellerDepositService(transactions, money,
                new TellerLedger(transactions, ledger), ledger,
                mock(LedgerEntryRepository.class), mock(NotificationClient.class));
    }

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
    }

    @Test
    void aRefusedDepositDoesNotClaimItsKeyForTheNextAttempt() {
        when(money.credit(eq(ACCOUNT), any()))
                .thenThrow(new IllegalStateException("Account service is unavailable"));

        RuntimeException refusedOnce = assertThrows(RuntimeException.class,
                () -> service.deposit(deposit("250.00"), KEY));
        assertEquals("Account service is unavailable", refusedOnce.getMessage(), refusedOnce.toString());
        verify(money, times(1)).credit(eq(ACCOUNT), any());

        List<Transaction> rows = transactions.findAll();
        assertEquals(1, rows.size(), rows.toString());
        assertEquals(TransactionStatus.REJECTED, rows.get(0).getStatus());
        assertNull(rows.get(0).getIdempotencyKey(), "a refused deposit still claims the operator's key");

        when(money.credit(eq(ACCOUNT), any())).thenReturn(account(new BigDecimal("250.00")));
        var retried = service.deposit(deposit("250.00"), KEY);

        verify(money, times(2)).credit(eq(ACCOUNT), any());
        assertEquals("COMPLETED", retried.getStatus());
        assertEquals(2, transactions.findAll().size(), "the retry posts its own row");
    }

    private TellerDepositRequest deposit(String amount) {
        return TellerDepositRequest.builder()
                .accountId(ACCOUNT)
                .amount(new BigDecimal(amount))
                .source(DepositSource.CASH)
                .reference("BRANCH-1")
                .narration("Cash at the branch")
                .build();
    }

    private AccountDto account(BigDecimal balance) {
        return AccountDto.builder()
                .id(ACCOUNT)
                .customerId(CUSTOMER)
                .accountNumber("202600000812")
                .balance(balance)
                .accountType("CURRENT")
                .active(true)
                .build();
    }
}
