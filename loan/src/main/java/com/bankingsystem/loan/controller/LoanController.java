package com.bankingsystem.loan.controller;

import java.util.List;

import com.bankingsystem.loan.service.LoanService;
import com.bankingsystem.contract.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.bankingsystem.loan.dto.LoanRepaymentDto;
import com.bankingsystem.loan.dto.CreateLoanRequest;
import com.bankingsystem.loan.dto.LoanDto;
import com.bankingsystem.loan.dto.RepaymentScheduleDto;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/loans")
@RequiredArgsConstructor
public class LoanController {

    private final LoanService loanService;

    @GetMapping
    public ResponseEntity<List<LoanDto>> getAllLoans() {
        List<LoanDto> response = loanService.getAllLoans();
        return ResponseEntity.ok(response);
    }
    
    @PostMapping("/apply")
    public ResponseEntity<LoanDto> applyLoan(@RequestBody CreateLoanRequest loanRequest) {
        LoanDto response = loanService.applyLoan(loanRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{loanId}")
    public ResponseEntity<LoanDto> getLoanById(@PathVariable Long loanId) {
        LoanDto response = loanService.getLoanById(loanId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/customer/{customerId}")
    public ResponseEntity<List<LoanDto>> getLoansByCustomerId(@PathVariable Long customerId) {
        List<LoanDto> response = loanService.getLoansByCustomerId(customerId);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{loanId}/approve")
    public ResponseEntity<LoanDto> approveLoan(@PathVariable Long loanId) {
        LoanDto response = loanService.approveLoan(loanId);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{loanId}/reject")
    public ResponseEntity<LoanDto> rejectLoan(@PathVariable Long loanId) {
        LoanDto response = loanService.rejectLoan(loanId);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{loanId}/paid")
    public ResponseEntity<LoanDto> markLoanAsPaid(@PathVariable Long loanId) {
        LoanDto response = loanService.markLoanAsPaid(loanId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/repayments")
    public ResponseEntity<LoanRepaymentDto> makeRepayment(@RequestBody LoanRepaymentDto repaymentRequest) {
        LoanRepaymentDto response = loanService.makeRepayment(repaymentRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{loanId}/repayments")
    public ResponseEntity<List<LoanRepaymentDto>> getRepaymentsByLoanId(@PathVariable Long loanId) {
        List<LoanRepaymentDto> response = loanService.getRepaymentsByLoanId(loanId);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/repayments/{repaymentId}/paid")
    public ResponseEntity<LoanRepaymentDto> markRepaymentAsPaid(@PathVariable Long repaymentId) {
        LoanRepaymentDto response = loanService.markRepaymentAsPaid(repaymentId);
        return ResponseEntity.ok(response);
    }
    @GetMapping("/{loanId}/repayment-schedule")
    public ResponseEntity<List<RepaymentScheduleDto>> getRepaymentSchedule(@PathVariable Long loanId) {
        List<RepaymentScheduleDto> response = loanService.getRepaymentSchedule(loanId);
        return ResponseEntity.ok(response);
    }
    @GetMapping("/status/{status}")
    public ResponseEntity<List<LoanDto>> getLoansByStatus(@PathVariable String status) {
       
        List<LoanDto> response = loanService.getLoansByStatus(status);
        return ResponseEntity.ok(response);
    }
    
    @PutMapping("/{loanId}/cancel")
    public ResponseEntity<LoanDto> cancelLoan(@PathVariable Long loanId) {
        LoanDto response = loanService.cancelLoan(loanId);
        return ResponseEntity.ok(response);
    }
   

    @GetMapping("/calculator")
    public ResponseEntity<ApiResponse<com.bankingsystem.loan.helper.LoanCalculator.LoanQuote>> calculateLoan(
            @org.springframework.web.bind.annotation.RequestParam java.math.BigDecimal amount,
            @org.springframework.web.bind.annotation.RequestParam Integer termInMonths,
            @org.springframework.web.bind.annotation.RequestParam Double interestRate) {
        return ResponseEntity.ok(ApiResponse.<com.bankingsystem.loan.helper.LoanCalculator.LoanQuote>builder()
                .success(true)
                .message("Loan quote calculated")
                .data(loanService.calculate(amount, termInMonths, interestRate))
                .build());
    }
}
