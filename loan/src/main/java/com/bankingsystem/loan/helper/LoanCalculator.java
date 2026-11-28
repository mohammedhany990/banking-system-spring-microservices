package com.bankingsystem.loan.helper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public final class LoanCalculator {

    private LoanCalculator() {
    }

    public record ScheduleEntry(int month, BigDecimal payment, BigDecimal principal, BigDecimal interest,
            BigDecimal remainingBalance) {
    }

    public record LoanQuote(BigDecimal monthlyPayment, BigDecimal totalPayment, BigDecimal totalInterest,
            List<ScheduleEntry> schedule) {
    }

    public static LoanQuote quote(BigDecimal principal, int termInMonths, double annualInterestRatePercent) {
        if (principal == null || principal.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Loan amount must be greater than zero");
        }
        if (termInMonths <= 0) {
            throw new IllegalArgumentException("Loan term must be greater than zero months");
        }
        if (annualInterestRatePercent < 0) {
            throw new IllegalArgumentException("Interest rate must be non-negative");
        }

        BigDecimal monthlyRate = BigDecimal.valueOf(annualInterestRatePercent / 100.0 / 12.0);
        BigDecimal monthlyPayment;
        if (monthlyRate.compareTo(BigDecimal.ZERO) == 0) {
            monthlyPayment = principal.divide(BigDecimal.valueOf(termInMonths), 2, RoundingMode.HALF_UP);
        } else {
            double r = monthlyRate.doubleValue();
            double payment = principal.doubleValue() * r / (1.0 - Math.pow(1.0 + r, -termInMonths));
            monthlyPayment = BigDecimal.valueOf(payment).setScale(2, RoundingMode.HALF_UP);
        }

        List<ScheduleEntry> schedule = new ArrayList<>();
        BigDecimal remaining = principal;
        BigDecimal totalPayment = BigDecimal.ZERO;
        for (int month = 1; month <= termInMonths; month++) {
            BigDecimal interest = remaining.multiply(monthlyRate).setScale(2, RoundingMode.HALF_UP);
            BigDecimal principalPart = monthlyPayment.subtract(interest);
            BigDecimal payment = monthlyPayment;
            if (month == termInMonths) {
                principalPart = remaining;
                payment = principalPart.add(interest);
            }
            remaining = remaining.subtract(principalPart);
            totalPayment = totalPayment.add(payment);
            schedule.add(new ScheduleEntry(month, payment, principalPart, interest, remaining));
        }

        return new LoanQuote(monthlyPayment, totalPayment, totalPayment.subtract(principal), schedule);
    }
}
