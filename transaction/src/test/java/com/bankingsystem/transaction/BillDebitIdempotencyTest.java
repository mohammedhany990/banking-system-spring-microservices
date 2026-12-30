package com.bankingsystem.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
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
import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionDirection;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.entity.TransactionType;
import com.bankingsystem.transaction.repository.TransactionRepository;
import com.bankingsystem.transaction.service.LedgerService;
import com.bankingsystem.transaction.statement.StatementPdfService;
import com.bankingsystem.transaction.service.TransactionReservation;
import com.bankingsystem.transaction.service.TransactionService;
import com.bankingsystem.transaction.service.TransferConfirmationService;
import com.bankingsystem.transaction.service.TransferLimitService;

/**
 * The bill payment writes the request key down before the money leaves the account, so the row is
 * the record of what was attempted. A row that was written and whose debit never happened (the
 * process stopped in between) must not let a retry take the money: the row already owns the key,
 * and the retry is answered from it.
 */
@DataJpaTest
class BillDebitIdempotencyTest {

    private static final Long ACCOUNT = 821L;
    private static final Long CUSTOMER = 9301L;
    private static final String KEY = "bill-request-1";

    @Autowired
    private TransactionRepository transactions;

    private AccountClient accounts;
    private TransactionService service;

    @BeforeEach
    void wire() {
        CallerContext.set(new AuthenticatedCaller("service", null, null, "SERVICE"));
        transactions.deleteAll();
        accounts = mock(AccountClient.class);
        when(accounts.debit(eq(ACCOUNT), any(AmountRequest.class)))
                .thenReturn(ApiResponse.<AccountDto>builder().success(true)
                        .data(AccountDto.builder().id(ACCOUNT).customerId(CUSTOMER)
                                .accountNumber("202600000821").balance(new BigDecimal("90.00"))
                                .accountType("CURRENT").active(true).build())
                        .build());
        service = new TransactionService(transactions, accounts, mock(CustomerClient.class),
                mock(NotificationClient.class), mock(TransferLimitService.class),
                mock(TransferConfirmationService.class), mock(StatementPdfService.class),
                mock(LedgerService.class), new InternalCallToken("a".repeat(40)),
                new TransactionReservation(transactions));
    }

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void aBillDebitTakesTheMoneyOnceAndARetryIsAnsweredFromTheLedger() {
        service.executeBillDebit(CUSTOMER, ACCOUNT, new BigDecimal("10.00"), "Electricity", "bill_payment",
                "ELEC", "INV-1", KEY);
        service.executeBillDebit(CUSTOMER, ACCOUNT, new BigDecimal("10.00"), "Electricity", "bill_payment",
                "ELEC", "INV-1", KEY);

        verify(accounts, times(1)).debit(eq(ACCOUNT), any(AmountRequest.class));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void aReservedDebitThatNeverFinishedIsNotTakenAgainByARetry() {
        transactions.saveAndFlush(Transaction.builder()
                .accountId(ACCOUNT)
                .customerId(CUSTOMER)
                .amount(new BigDecimal("10.00"))
                .type(TransactionType.BILL_PAYMENT)
                .direction(TransactionDirection.OUT)
                .status(TransactionStatus.PENDING)
                .description("Electricity")
                .transactionDate(LocalDateTime.now())
                .referenceNumber("TXN-RESERVED")
                .idempotencyKey(KEY)
                .build());

        service.executeBillDebit(CUSTOMER, ACCOUNT, new BigDecimal("10.00"), "Electricity", "bill_payment",
                "ELEC", "INV-1", KEY);

        verify(accounts, never()).debit(eq(ACCOUNT), any(AmountRequest.class));
        assertEquals(1, transactions.findAll().stream().filter(row -> KEY.equals(row.getIdempotencyKey())).count());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void aRefusedBillDebitGivesItsKeyBack() {
        when(accounts.debit(eq(ACCOUNT), any(AmountRequest.class)))
                .thenThrow(new IllegalStateException("Insufficient balance"));

        assertThrows(RuntimeException.class, () -> service.executeBillDebit(CUSTOMER, ACCOUNT,
                new BigDecimal("10.00"), "Electricity", "bill_payment", "ELEC", "INV-1", KEY));

        when(accounts.debit(eq(ACCOUNT), any(AmountRequest.class)))
                .thenReturn(ApiResponse.<AccountDto>builder().success(true)
                        .data(AccountDto.builder().id(ACCOUNT).customerId(CUSTOMER)
                                .accountNumber("202600000821").balance(new BigDecimal("90.00"))
                                .accountType("CURRENT").active(true).build())
                        .build());
        service.executeBillDebit(CUSTOMER, ACCOUNT, new BigDecimal("10.00"), "Electricity", "bill_payment",
                "ELEC", "INV-1", KEY);

        verify(accounts, times(2)).debit(eq(ACCOUNT), any(AmountRequest.class));
    }
}
