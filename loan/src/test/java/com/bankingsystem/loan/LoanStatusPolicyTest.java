package com.bankingsystem.loan;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.bankingsystem.loan.entity.LoanRepayment;
import com.bankingsystem.loan.entity.LoanStatus;
import com.bankingsystem.loan.helper.LoanStatusPolicy;

class LoanStatusPolicyTest {

    private final LocalDate today = LocalDate.of(2026, 12, 27);

    @Test
    void everyInstallmentPaidMeansTheLoanIsPaidOff() {
        List<LoanRepayment> schedule = List.of(
                installment(today.minusMonths(1), true),
                installment(today.plusMonths(1), true));
        assertEquals(LoanStatus.PAID, LoanStatusPolicy.forInstallments(schedule, today));
    }

    @Test
    void anInstallmentPastItsDueDateMakesTheLoanOverdue() {
        List<LoanRepayment> schedule = List.of(
                installment(today.minusDays(1), false),
                installment(today.plusMonths(1), false));
        assertEquals(LoanStatus.OVERDUE, LoanStatusPolicy.forInstallments(schedule, today));
    }

    @Test
    void installmentsStillInTheFutureKeepTheLoanActive() {
        List<LoanRepayment> schedule = List.of(
                installment(today, false),
                installment(today.plusMonths(1), false));
        assertEquals(LoanStatus.ACTIVE, LoanStatusPolicy.forInstallments(schedule, today));
    }

    @Test
    void payingTheLastOverdueInstallmentReturnsTheLoanToActive() {
        List<LoanRepayment> schedule = List.of(
                installment(today.minusMonths(2), true),
                installment(today.minusDays(1), true),
                installment(today.plusMonths(1), false));
        assertEquals(LoanStatus.ACTIVE, LoanStatusPolicy.forInstallments(schedule, today));
    }

    @Test
    void aLoanWithNoScheduleIsActive() {
        assertEquals(LoanStatus.ACTIVE, LoanStatusPolicy.forInstallments(List.of(), today));
    }

    private LoanRepayment installment(LocalDate dueDate, boolean paid) {
        return LoanRepayment.builder()
                .loanId(1L)
                .dueDate(dueDate)
                .amount(new BigDecimal("467.05"))
                .isPaid(paid)
                .amountPaid(paid ? new BigDecimal("467.05") : BigDecimal.ZERO)
                .build();
    }
}
