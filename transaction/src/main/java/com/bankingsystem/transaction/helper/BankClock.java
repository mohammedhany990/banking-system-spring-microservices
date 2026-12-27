package com.bankingsystem.transaction.helper;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The bank's own calendar. A customer's daily ceiling, a transfer dated for today and the ones
 * the scheduler sends all turn over at midnight where the bank is, not where the container
 * happens to run. Every question this service asks about "today" is answered here, so the answer
 * cannot drift between screens.
 */
@Component
public class BankClock {

    private final Clock clock;
    private final ZoneId zone;

    @Autowired
    public BankClock(@Value("${banking.bank-zone:Africa/Cairo}") String zone) {
        this(Clock.systemDefaultZone(), ZoneId.of(zone));
    }

    public BankClock(Clock clock, ZoneId zone) {
        this.clock = clock.withZone(zone);
        this.zone = zone;
    }

    /** The date it is at the bank. */
    public LocalDate today() {
        return LocalDate.now(clock);
    }

    /**
     * The first moment of a bank day, in the same wall clock this service writes its timestamps
     * in. When the container runs on the bank's zone the two are the same number; when it does
     * not, the day still starts at midnight at the bank and the rows are read in the frame they
     * were written in.
     */
    public LocalDateTime startOfDay(LocalDate date) {
        return LocalDateTime.ofInstant(date.atStartOfDay(zone).toInstant(), ZoneId.systemDefault());
    }
}
