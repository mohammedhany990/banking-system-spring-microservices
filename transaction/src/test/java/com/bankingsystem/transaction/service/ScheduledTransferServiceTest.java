package com.bankingsystem.transaction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.transaction.client.CustomerClient;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.CreateNotificationDto;
import com.bankingsystem.transaction.dto.CustomerDto;
import com.bankingsystem.transaction.dto.TransactionResponse;
import com.bankingsystem.transaction.entity.ScheduledTransfer;
import com.bankingsystem.transaction.exception.InsufficientBalanceException;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.helper.BankClock;
import com.bankingsystem.transaction.repository.ScheduledTransferRepository;

/**
 * The bank day decides when a dated transfer is due, and a transfer that cannot go out must say
 * so: the customer is told what happened and why, in words their screen can translate.
 */
class ScheduledTransferServiceTest {

    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    private static final Long CUSTOMER = 7L;

    private final ScheduledTransferRepository scheduled = mock(ScheduledTransferRepository.class);

    private final TransactionService transactions = mock(TransactionService.class);
    private final TransferConfirmationService confirmations = mock(TransferConfirmationService.class);

    private final CustomerClient customers = mock(CustomerClient.class);

    private final NotificationClient notifications = mock(NotificationClient.class);

    private ScheduledTransferService serviceAt(String instant) {
        return new ScheduledTransferService(scheduled, transactions, confirmations,
                new BankClock(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC), CAIRO),
                new FailedScheduledTransferNotifier(customers, notifications));
    }

    private ScheduledTransferService serviceThatCanTellTheCustomer() {
        return new ScheduledTransferService(scheduled, transactions, confirmations,
                new BankClock(Clock.system(CAIRO), CAIRO),
                new FailedScheduledTransferNotifier(customers, notifications));
    }

    @Test
    void aTransferDatedTodayIsDueJustAfterMidnightInCairo() {
        when(scheduled.findByStatusAndExecuteOnLessThanEqual(any(), any())).thenReturn(List.of());

        assertEquals(0, serviceAt("2026-02-28T22:30:00Z").executeDue());

        ArgumentCaptor<LocalDate> due = ArgumentCaptor.forClass(LocalDate.class);
        verify(scheduled).findByStatusAndExecuteOnLessThanEqual(eq(ScheduledTransfer.Status.SCHEDULED), due.capture());
        assertEquals(LocalDate.of(2026, 3, 1), due.getValue());
    }

    @Test
    void yesterdayInCairoCannotBeScheduledEvenWhileTheServerStillSaysYesterday() {
        CallerContext.set(new AuthenticatedCaller("cismoke", 1L, 9L, "CUSTOMER"));
        try {
            ScheduledTransferService service = serviceAt("2026-02-28T22:30:00Z");

            assertThrows(InvalidTransactionException.class, () -> service.create(1L, "1000000001",
                    new BigDecimal("50.00"), "Rent", LocalDate.of(2026, 2, 28)));
        } finally {
            CallerContext.clear();
        }
    }

    private ScheduledTransfer dueTransfer(long id) {
        return ScheduledTransfer.builder()
                .id(id)
                .customerId(CUSTOMER)
                .fromAccountId(1L)
                .toAccountId(2L)
                .toAccountNumber("202600000009")
                .amount(new BigDecimal("75.00"))
                .description("Rent share")
                .executeOn(LocalDate.now(CAIRO))
                .status(ScheduledTransfer.Status.SCHEDULED)
                .build();
    }

    private void theTransfersDueAre(ScheduledTransfer... due) {
        when(scheduled.findByStatusAndExecuteOnLessThanEqual(eq(ScheduledTransfer.Status.SCHEDULED), any()))
                .thenReturn(List.of(due));
        when(scheduled.claim(any(), any())).thenReturn(1);
    }

    private void theCustomerHasAnEmail() {
        when(customers.getCustomerById(CUSTOMER)).thenReturn(ApiResponse.<CustomerDto>builder()
                .success(true)
                .data(CustomerDto.builder().id(CUSTOMER).firstName("Journey").email("journey@example.com").build())
                .build());
    }

    @Test
    void aFailedTransferIsMarkedFailedAndTheCustomerIsToldWhy() {
        ScheduledTransfer due = dueTransfer(11L);
        theTransfersDueAre(due);
        when(transactions.executeScheduledTransfer(due))
                .thenThrow(new InsufficientBalanceException("Insufficient balance"));
        theCustomerHasAnEmail();

        assertEquals(0, serviceThatCanTellTheCustomer().executeDue());

        assertEquals(ScheduledTransfer.Status.FAILED, due.getStatus());
        assertEquals("INSUFFICIENT_FUNDS", due.getFailureReason());
        assertNull(due.getReferenceNumber());
        ArgumentCaptor<CreateNotificationDto> sent = ArgumentCaptor.forClass(CreateNotificationDto.class);
        verify(notifications).createNotification(sent.capture());
        assertEquals("SCHEDULED_TRANSFER_FAILED", sent.getValue().getType());
        assertEquals("INSUFFICIENT_FUNDS", sent.getValue().getReasonCode());
        assertEquals(CUSTOMER, sent.getValue().getCustomerId());
        assertEquals("journey@example.com", sent.getValue().getCustomerEmail());
        assertTrue(sent.getValue().getMessage().contains("75.00"), sent.getValue().getMessage());
        assertTrue(sent.getValue().getMessage().contains("account ****0009"), sent.getValue().getMessage());
        assertTrue(sent.getValue().getMessage().contains("will not be retried"), sent.getValue().getMessage());
    }

    @Test
    void oneFailingTransferDoesNotStopTheNextOne() {
        ScheduledTransfer failing = dueTransfer(11L);
        ScheduledTransfer succeeding = dueTransfer(12L);
        theTransfersDueAre(failing, succeeding);
        when(transactions.executeScheduledTransfer(failing))
                .thenThrow(new InsufficientBalanceException("Insufficient balance"));
        when(transactions.executeScheduledTransfer(succeeding))
                .thenReturn(TransactionResponse.builder().referenceNumber("TXN-0000000001").build());
        theCustomerHasAnEmail();

        assertEquals(1, serviceThatCanTellTheCustomer().executeDue());

        assertEquals(ScheduledTransfer.Status.EXECUTED, succeeding.getStatus());
        assertEquals("TXN-0000000001", succeeding.getReferenceNumber());
        assertEquals(ScheduledTransfer.Status.FAILED, failing.getStatus());
        verify(scheduled, times(2)).save(any(ScheduledTransfer.class));
    }

    @Test
    void aNoticeThatCannotBeSentDoesNotUndoTheFailure() {
        ScheduledTransfer due = dueTransfer(11L);
        theTransfersDueAre(due);
        when(transactions.executeScheduledTransfer(due))
                .thenThrow(new InsufficientBalanceException("Insufficient balance"));
        theCustomerHasAnEmail();
        when(notifications.createNotification(any(CreateNotificationDto.class)))
                .thenThrow(new IllegalStateException("The notification service is down"));

        assertEquals(0, serviceThatCanTellTheCustomer().executeDue());

        assertEquals(ScheduledTransfer.Status.FAILED, due.getStatus());
        assertEquals("INSUFFICIENT_FUNDS", due.getFailureReason());
        verify(scheduled).save(due);
    }

    @Test
    void aCustomerWithoutAnEmailGetsNoNotice() {
        ScheduledTransfer due = dueTransfer(11L);
        theTransfersDueAre(due);
        when(transactions.executeScheduledTransfer(due))
                .thenThrow(new InsufficientBalanceException("Insufficient balance"));
        when(customers.getCustomerById(CUSTOMER)).thenReturn(ApiResponse.<CustomerDto>builder()
                .success(false)
                .build());

        assertEquals(0, serviceThatCanTellTheCustomer().executeDue());

        assertEquals(ScheduledTransfer.Status.FAILED, due.getStatus());
        assertNotNull(due.getFailureReason());
        verify(notifications, never()).createNotification(any(CreateNotificationDto.class));
    }
}
