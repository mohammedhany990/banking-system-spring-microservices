package com.bankingsystem.loan.helper;

import java.time.LocalDate;
import java.util.List;

import com.bankingsystem.loan.entity.LoanRepayment;
import com.bankingsystem.loan.entity.LoanStatus;

/**
 * The state of a loan that has been paid out follows its installments: it is PAID once nothing is
 * left, OVERDUE while any installment sits past its due date, and ACTIVE otherwise. Nothing else
 * may decide that a loan is settled.
 */
public final class LoanStatusPolicy {

    private LoanStatusPolicy() {
    }

    public static LoanStatus forInstallments(List<LoanRepayment> installments, LocalDate today) {
        if (installments == null || installments.isEmpty()) {
            return LoanStatus.ACTIVE;
        }
        boolean unpaidLeft = false;
        boolean pastDue = false;
        for (LoanRepayment installment : installments) {
            if (Boolean.TRUE.equals(installment.getIsPaid())) {
                continue;
            }
            unpaidLeft = true;
            if (installment.getDueDate() != null && installment.getDueDate().isBefore(today)) {
                pastDue = true;
            }
        }
        if (!unpaidLeft) {
            return LoanStatus.PAID;
        }
        return pastDue ? LoanStatus.OVERDUE : LoanStatus.ACTIVE;
    }
}
