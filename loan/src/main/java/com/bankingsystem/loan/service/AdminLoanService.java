package com.bankingsystem.loan.service;

import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.loan.dto.LoanDto;
import com.bankingsystem.loan.exception.LoanValidationException;
import com.bankingsystem.loan.helper.CallerIdentity;

import lombok.RequiredArgsConstructor;

/**
 * The loan half of the admin area. The status change itself is the existing loan logic, so a
 * decision taken here produces exactly the repayment schedule an approval always produced; what
 * this adds is the reason the administrator gave and the audit row that records it.
 */
@Service
@RequiredArgsConstructor
public class AdminLoanService {

    private final LoanService loanService;
    private final LoanAuditTrail loanAuditTrail;

    @Transactional(readOnly = true)
    public List<LoanDto> applications(String status) {
        CallerIdentity.requireBankWork();
        return loanService.getLoansByStatus(status == null || status.isBlank() ? "PENDING" : status);
    }

    @Transactional(readOnly = true)
    public List<LoanDto> ofCustomer(Long customerId) {
        CallerIdentity.requireBankWork();
        return loanService.getLoansOfCustomerForStaff(customerId);
    }

    @Transactional
    public LoanDto decide(Long loanId, boolean approved, String reason) {
        CallerIdentity.requireBankWork();
        String recordedReason = reason == null || reason.isBlank() ? null : reason.trim();
        LoanDto loan = approved ? loanService.approveLoan(loanId) : loanService.rejectLoan(loanId);
        loanAuditTrail.record(loanId, loan.getCustomerId(),
                approved ? "LOAN_APPROVED" : "LOAN_REJECTED",
                (approved ? "Approved loan " : "Rejected loan ") + loanId + " for " + loan.getAmount(),
                approved ? "loan_approved" : "loan_rejected",
                String.valueOf(loanId), String.format(Locale.US, "%,.2f", loan.getAmount()),
                recordedReason);
        return loan;
    }
}
