package com.bankingsystem.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.BillersResponse;
import com.bankingsystem.transaction.entity.BillPayment;
import com.bankingsystem.transaction.exception.BillAmountAboveLimitException;
import com.bankingsystem.transaction.exception.InsufficientBalanceException;
import com.bankingsystem.transaction.repository.BillPaymentRepository;
import com.bankingsystem.transaction.service.BillPaymentLedger;
import com.bankingsystem.transaction.service.BillPaymentService;
import com.bankingsystem.transaction.service.TransactionService;

class BillPaymentServiceTest {

    private static final long CUSTOMER = 7L;
    private static final long ACCOUNT = 70L;

    private BillPaymentRepository payments;
    private BillPaymentLedger ledger;
    private TransactionService transactionService;
    private BillPaymentService service;

    @BeforeEach
    void setUp() {
        payments = mock(BillPaymentRepository.class);
        ledger = mock(BillPaymentLedger.class);
        transactionService = mock(TransactionService.class);
        service = new BillPaymentService(payments, ledger, transactionService);
        ReflectionTestUtils.setField(service, "maxAmount", new BigDecimal("50000"));

        CallerContext.set(new AuthenticatedCaller("mohammed", 1L, CUSTOMER, "CUSTOMER"));
        when(transactionService.getAccountForInternal(ACCOUNT))
                .thenReturn(AccountDto.builder().id(ACCOUNT).customerId(CUSTOMER).active(true).build());
        when(ledger.recordPending(any())).thenAnswer(call -> call.getArgument(0));
        when(ledger.recordCompleted(any())).thenAnswer(call -> {
            BillPayment payment = call.getArgument(0);
            payment.setStatus(BillPaymentLedger.COMPLETED);
            return payment;
        });
        when(ledger.recordFailed(any())).thenAnswer(call -> {
            BillPayment payment = call.getArgument(0);
            payment.setStatus(BillPaymentLedger.FAILED);
            return payment;
        });
    }

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
    }

    private BillPayment pay(String key) {
        return service.pay(ACCOUNT, "ELEC", "INV-1001", new BigDecimal("75.00"), key);
    }

    @Test
    void thePaymentIsWrittenDownBeforeTheMoneyIsAskedFor() {
        when(payments.findByCustomerIdAndIdempotencyKey(CUSTOMER, "key-1")).thenReturn(Optional.empty());

        BillPayment paid = pay("key-1");

        InOrder order = inOrder(ledger, transactionService);
        order.verify(ledger).recordPending(any());
        order.verify(transactionService).executeBillDebit(eq(CUSTOMER), eq(ACCOUNT), eq(new BigDecimal("75.00")),
                anyString(), eq("bill_payment"), anyString(), anyString(), eq("key-1"));
        order.verify(ledger).recordCompleted(any());
        assertEquals(BillPaymentLedger.COMPLETED, paid.getStatus());
        verify(ledger, never()).recordFailed(any());
    }

    @Test
    void aLostAnswerIsAnsweredFromTheLedgerInsteadOfChargingAgain() {
        BillPayment pending = BillPayment.builder().customerId(CUSTOMER).accountId(ACCOUNT)
                .billerCode("ELEC").billerName("Electricity Company").billReference("INV-1001")
                .amount(new BigDecimal("75.00")).status(BillPaymentLedger.PENDING).idempotencyKey("key-1").build();
        when(payments.findByCustomerIdAndIdempotencyKey(CUSTOMER, "key-1")).thenReturn(Optional.of(pending));
        org.mockito.Mockito.doThrow(new IllegalStateException("The account service answered 504"))
                .when(transactionService).executeBillDebit(anyLong(), anyLong(), any(), anyString(), anyString(), anyString(), anyString(), anyString());
        when(transactionService.billDebitApplied(CUSTOMER, "key-1")).thenReturn(true);

        BillPayment paid = pay("key-1");

        assertEquals(BillPaymentLedger.COMPLETED, paid.getStatus());
        verify(ledger, never()).recordFailed(any());
        verify(ledger, never()).recordPending(any());
    }

    @Test
    void aRefusedDebitMarksThePaymentFailedAndIsReported() {
        when(payments.findByCustomerIdAndIdempotencyKey(CUSTOMER, "key-1")).thenReturn(Optional.empty());
        org.mockito.Mockito.doThrow(new InsufficientBalanceException("Insufficient balance"))
                .when(transactionService).executeBillDebit(anyLong(), anyLong(), any(), anyString(), anyString(), anyString(), anyString(), anyString());
        when(transactionService.billDebitApplied(CUSTOMER, "key-1")).thenReturn(false);

        assertThrows(InsufficientBalanceException.class, () -> pay("key-1"));
        verify(ledger).recordFailed(any());
        verify(ledger, never()).recordCompleted(any());
    }

    @Test
    void aCompletedPaymentIsAnsweredWithoutChargingAgain() {
        BillPayment completed = BillPayment.builder().customerId(CUSTOMER).accountId(ACCOUNT)
                .billerCode("ELEC").billerName("Electricity Company").billReference("INV-1001")
                .amount(new BigDecimal("75.00")).status(BillPaymentLedger.COMPLETED).idempotencyKey("key-1").build();
        when(payments.findByCustomerIdAndIdempotencyKey(CUSTOMER, "key-1")).thenReturn(Optional.of(completed));

        BillPayment paid = pay("key-1");

        assertSame(completed, paid);
        verifyNoInteractions(ledger);
        verify(transactionService, never()).executeBillDebit(anyLong(), anyLong(), any(), anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void theRequestKeyIsLookedUpWithTheCustomerThatIsPaying() {
        when(payments.findByCustomerIdAndIdempotencyKey(CUSTOMER, "shared-key")).thenReturn(Optional.empty());

        pay("shared-key");

        verify(payments).findByCustomerIdAndIdempotencyKey(CUSTOMER, "shared-key");
        verify(transactionService).executeBillDebit(eq(CUSTOMER), eq(ACCOUNT), any(), anyString(),
                eq("bill_payment"), anyString(), anyString(), eq("shared-key"));
    }

    @Test
    void aBillAboveTheCeilingIsRefusedBeforeAnythingIsWritten() {
        assertThrows(BillAmountAboveLimitException.class,
                () -> service.pay(ACCOUNT, "ELEC", "INV-1001", new BigDecimal("50000.01"), "key-1"));

        verifyNoInteractions(ledger);
        verify(payments, never()).saveAndFlush(any());
        verify(transactionService, never()).executeBillDebit(anyLong(), anyLong(), any(), anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void theBillerCatalogueCarriesTheBankNameForEachLanguage() {
        BillersResponse catalogue = service.billers();

        assertEquals(java.util.List.of("ELEC", "INTERNET", "MOBILE", "WATER"),
                catalogue.billers().stream().map(com.bankingsystem.transaction.dto.BillerView::code).toList());
        // Every biller has a name in both languages, so a screen never falls back to a code.
        assertTrue(catalogue.billers().stream().allMatch(b ->
                b.name() != null && !b.name().isBlank() && b.nameAr() != null && !b.nameAr().isBlank()));
        assertEquals(0, new BigDecimal("50000").compareTo(catalogue.maxAmount()));
    }
}
