package com.bankingsystem.transaction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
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

import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.transaction.entity.ScheduledTransfer;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.helper.BankClock;
import com.bankingsystem.transaction.repository.ScheduledTransferRepository;

class ScheduledTransferServiceTest {

    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    private final ScheduledTransferRepository scheduled = mock(ScheduledTransferRepository.class);
    private final TransactionService transactions = mock(TransactionService.class);
    private final TransferConfirmationService confirmations = mock(TransferConfirmationService.class);

    private ScheduledTransferService serviceAt(String instant) {
        return new ScheduledTransferService(scheduled, transactions, confirmations,
                new BankClock(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC), CAIRO));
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
}
