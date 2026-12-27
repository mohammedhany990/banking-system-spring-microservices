package com.bankingsystem.transaction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.transaction.entity.TransferLimit;
import com.bankingsystem.transaction.helper.BankClock;
import com.bankingsystem.transaction.repository.TransactionRepository;
import com.bankingsystem.transaction.repository.TransferLimitRepository;

class TransferLimitServiceTest {

    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    private final TransferLimitRepository limits = mock(TransferLimitRepository.class);
    private final TransactionRepository transactions = mock(TransactionRepository.class);
    private final CustomerAccounts accounts = mock(CustomerAccounts.class);

    private TransferLimitService serviceAt(String instant) {
        return new TransferLimitService(limits, transactions, accounts,
                new BankClock(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC), CAIRO));
    }

    private TransferLimit limit(String daily, String monthly) {
        return TransferLimit.builder()
                .customerId(9L)
                .dailyLimit(daily == null ? null : new BigDecimal(daily))
                .monthlyLimit(monthly == null ? null : new BigDecimal(monthly))
                .updatedAt(LocalDateTime.of(2026, 1, 1, 0, 0))
                .build();
    }

    private Instant instantOf(LocalDateTime wallClock) {
        return wallClock.atZone(ZoneId.systemDefault()).toInstant();
    }

    @Test
    void aTransferJustAfterMidnightInCairoIsCountedAgainstTheNewDay() {
        TransferLimitService service = serviceAt("2026-02-28T22:30:00Z");
        when(limits.findByCustomerId(9L)).thenReturn(Optional.of(limit("1000.00", null)));
        when(accounts.idsOf(9L)).thenReturn(List.of(4L));
        when(transactions.sumTransferredOut(eq(List.of(4L)), any(), any())).thenReturn(BigDecimal.ZERO);

        service.check(9L, new BigDecimal("100.00"));

        ArgumentCaptor<LocalDateTime> from = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> to = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(transactions).sumTransferredOut(eq(List.of(4L)), from.capture(), to.capture());
        assertEquals(Instant.parse("2026-02-28T22:00:00Z"), instantOf(from.getValue()));
        assertEquals(Instant.parse("2026-03-01T22:00:00Z"), instantOf(to.getValue()));
    }

    @Test
    void theLimitsScreenCountsTodayAndThisMonthInTheBanksZone() {
        TransferLimitService service = serviceAt("2026-02-28T22:30:00Z");
        when(limits.findByCustomerId(9L)).thenReturn(Optional.of(limit("1000.00", "5000.00")));
        when(accounts.idsOf(9L)).thenReturn(List.of(4L));
        when(transactions.sumTransferredOut(eq(List.of(4L)), any(), any())).thenReturn(new BigDecimal("250.00"));

        CallerContext.set(new AuthenticatedCaller("cismoke", 1L, 9L, "CUSTOMER"));
        try {
            service.view();
        } finally {
            CallerContext.clear();
        }

        ArgumentCaptor<LocalDateTime> from = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> to = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(transactions, times(2)).sumTransferredOut(eq(List.of(4L)), from.capture(), to.capture());
        assertEquals(Instant.parse("2026-02-28T22:00:00Z"), instantOf(from.getAllValues().get(0)));
        assertEquals(Instant.parse("2026-03-01T22:00:00Z"), instantOf(to.getAllValues().get(0)));
        assertEquals(Instant.parse("2026-02-28T22:00:00Z"), instantOf(from.getAllValues().get(1)));
        assertEquals(Instant.parse("2026-03-31T22:00:00Z"), instantOf(to.getAllValues().get(1)));
    }
}
