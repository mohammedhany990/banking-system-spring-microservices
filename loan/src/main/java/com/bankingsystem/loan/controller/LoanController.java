package com.bankingsystem.loan.controller;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.loan.dto.CreateLoanRequest;
import com.bankingsystem.loan.dto.LoanDto;
import com.bankingsystem.loan.dto.LoanProductDto;
import com.bankingsystem.loan.dto.LoanRejectionRequest;
import com.bankingsystem.loan.dto.LoanRepaymentDto;
import com.bankingsystem.loan.dto.PayInstallmentRequest;
import com.bankingsystem.loan.dto.RepaymentScheduleDto;
import com.bankingsystem.loan.helper.LoanCalculator;
import com.bankingsystem.loan.service.AdminLoanService;
import com.bankingsystem.loan.service.LoanService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/loans")
@RequiredArgsConstructor
public class LoanController {

    private final LoanService loanService;
    private final AdminLoanService adminLoanService;

    @GetMapping("/products")
    public ResponseEntity<List<LoanProductDto>> getLoanProducts() {
        return ResponseEntity.ok(loanService.getLoanProducts());
    }

    @GetMapping
    public ResponseEntity<List<LoanDto>> getAllLoans() {
        return ResponseEntity.ok(loanService.getAllLoans());
    }

    @PostMapping("/apply")
    public ResponseEntity<LoanDto> applyLoan(@RequestBody CreateLoanRequest loanRequest) {
        return ResponseEntity.status(HttpStatus.CREATED).body(loanService.applyLoan(loanRequest));
    }

    @GetMapping("/{loanId}")
    public ResponseEntity<LoanDto> getLoanById(@PathVariable Long loanId) {
        return ResponseEntity.ok(loanService.getLoanById(loanId));
    }

    @GetMapping("/customer/{customerId}")
    public ResponseEntity<List<LoanDto>> getLoansByCustomerId(@PathVariable Long customerId) {
        return ResponseEntity.ok(loanService.getLoansByCustomerId(customerId));
    }

    @GetMapping("/status/{status}")
    public ResponseEntity<List<LoanDto>> getLoansByStatus(@PathVariable String status) {
        return ResponseEntity.ok(loanService.getLoansByStatus(status));
    }

    @PutMapping("/{loanId}/approve")
    public ResponseEntity<LoanDto> approveLoan(@PathVariable Long loanId) {
        return ResponseEntity.ok(loanService.approveLoan(loanId));
    }

    @PutMapping("/{loanId}/reject")
    public ResponseEntity<LoanDto> rejectLoan(@PathVariable Long loanId,
            @Valid @RequestBody LoanRejectionRequest request) {
        return ResponseEntity.ok(adminLoanService.decide(loanId, false, request.getReason()));
    }

    @PutMapping("/{loanId}/cancel")
    public ResponseEntity<LoanDto> cancelLoan(@PathVariable Long loanId) {
        return ResponseEntity.ok(loanService.cancelLoan(loanId));
    }

    @GetMapping("/{loanId}/repayment-schedule")
    public ResponseEntity<List<RepaymentScheduleDto>> getRepaymentSchedule(@PathVariable Long loanId) {
        return ResponseEntity.ok(loanService.getRepaymentSchedule(loanId));
    }

    @GetMapping("/{loanId}/repayments")
    public ResponseEntity<List<LoanRepaymentDto>> getRepaymentsByLoanId(@PathVariable Long loanId) {
        return ResponseEntity.ok(loanService.getRepaymentsByLoanId(loanId));
    }

    @PostMapping("/{loanId}/repayments/{repaymentId}/pay")
    public ResponseEntity<LoanDto> payInstallment(@PathVariable Long loanId, @PathVariable Long repaymentId,
            @RequestBody PayInstallmentRequest request) {
        return ResponseEntity.ok(loanService.payInstallment(loanId, repaymentId, request.getAccountId()));
    }

    @GetMapping("/calculator")
    public ResponseEntity<ApiResponse<LoanCalculator.LoanQuote>> calculateLoan(
            @RequestParam BigDecimal amount,
            @RequestParam Integer termInMonths,
            @RequestParam(required = false) String productCode) {
        return ResponseEntity.ok(ApiResponse.<LoanCalculator.LoanQuote>builder()
                .success(true)
                .message("Loan quote calculated")
                .data(loanService.calculate(amount, termInMonths, productCode))
                .build());
    }
}
