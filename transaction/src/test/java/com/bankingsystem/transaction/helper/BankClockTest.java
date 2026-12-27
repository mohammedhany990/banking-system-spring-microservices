package com.bankingsystem.transaction.helper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class BankClockTest {

    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    private BankClock at(String instant) {
        return new BankClock(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC), CAIRO);
    }

    @Test
    void halfPastMidnightInCairoIsAlreadyTheNewDay() {
        assertEquals(LocalDate.of(2026, 3, 1), at("2026-02-28T22:30:00Z").today());
    }

    @Test
    void halfPastElevenAtNightInCairoIsStillTheSameDay() {
        assertEquals(LocalDate.of(2026, 2, 28), at("2026-02-28T21:30:00Z").today());
    }

    @Test
    void aBankDayStartsAtMidnightInCairoWhateverZoneTheServerRunsIn() {
        BankClock clock = at("2026-02-28T22:30:00Z");

        LocalDateTime start = clock.startOfDay(LocalDate.of(2026, 3, 1));
        LocalDateTime next = clock.startOfDay(LocalDate.of(2026, 3, 2));

        assertEquals(Instant.parse("2026-02-28T22:00:00Z"),
                start.atZone(ZoneId.systemDefault()).toInstant());
        assertEquals(Instant.parse("2026-03-01T22:00:00Z"),
                next.atZone(ZoneId.systemDefault()).toInstant());
    }

    @Test
    void theBankDayFollowsCairosSummerTime() {
        BankClock clock = at("2026-06-30T22:30:00Z");

        assertEquals(LocalDate.of(2026, 7, 1), clock.today());
        assertEquals(Instant.parse("2026-06-30T21:00:00Z"),
                clock.startOfDay(LocalDate.of(2026, 7, 1)).atZone(ZoneId.systemDefault()).toInstant());
    }
}
