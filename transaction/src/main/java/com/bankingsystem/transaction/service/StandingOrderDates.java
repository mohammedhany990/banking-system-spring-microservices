package com.bankingsystem.transaction.service;

import java.time.LocalDate;

import com.bankingsystem.transaction.entity.StandingOrder;

final class StandingOrderDates {

    private StandingOrderDates() {
    }

    static LocalDate next(StandingOrder order, LocalDate due, LocalDate today) {
        if (order.getFrequency() == StandingOrder.Frequency.WEEKLY) {
            LocalDate next = due.plusWeeks(1);
            while (next.isBefore(today)) {
                next = next.plusWeeks(1);
            }
            return next;
        }
        int day = order.getScheduledDay() == null ? due.getDayOfMonth() : order.getScheduledDay();
        LocalDate next = sameDayNextMonth(due, day);
        while (next.isBefore(today)) {
            next = sameDayNextMonth(next, day);
        }
        return next;
    }

    private static LocalDate sameDayNextMonth(LocalDate from, int day) {
        LocalDate next = from.plusMonths(1);
        return next.withDayOfMonth(Math.min(day, next.lengthOfMonth()));
    }
}
