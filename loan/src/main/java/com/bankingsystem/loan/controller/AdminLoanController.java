package com.bankingsystem.loan.controller;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.AuditEntryDto;
import com.bankingsystem.loan.dto.LoanDecisionRequest;
import com.bankingsystem.loan.dto.LoanDto;
import com.bankingsystem.loan.service.AdminLoanService;
import com.bankingsystem.loan.service.LoanAuditTrail;

import jakarta.validation.Valid;
import com.bankingsystem.loan.helper.CallerIdentity;

import lombok.RequiredArgsConstructor;

/** Loan applications for an administrator, and the decision on each one. */
@RestController
@RequestMapping("/api/v1/admin/loans")
@RequiredArgsConstructor
public class AdminLoanController {

    private final AdminLoanService adminLoanService;
    private final LoanAuditTrail loanAuditTrail;

    @GetMapping
    public ResponseEntity<ApiResponse<List<LoanDto>>> applications(
            @RequestParam(defaultValue = "PENDING") String status) {
        CallerIdentity.requireBankWork();
        return ResponseEntity.ok(ApiResponse.<List<LoanDto>>builder()
                .success(true)
                .message("Loan applications")
                .data(adminLoanService.applications(status))
                .build());
    }

    @GetMapping("/customer/{customerId}")
    public ResponseEntity<ApiResponse<List<LoanDto>>> ofCustomer(@PathVariable Long customerId) {
        CallerIdentity.requireBankWork();
        return ResponseEntity.ok(ApiResponse.<List<LoanDto>>builder()
                .success(true)
                .message("Customer loans")
                .data(adminLoanService.ofCustomer(customerId))
                .build());
    }

    @PostMapping("/{loanId}/decision")
    public ResponseEntity<ApiResponse<LoanDto>> decide(@PathVariable Long loanId,
            @Valid @RequestBody LoanDecisionRequest request) {
        CallerIdentity.requireBankWork();
        return ResponseEntity.ok(ApiResponse.<LoanDto>builder()
                .success(true)
                .message("Decision recorded")
                .data(adminLoanService.decide(loanId, Boolean.TRUE.equals(request.getApproved()), request.getReason()))
                .build());
    }

    @GetMapping("/audit")
    public ResponseEntity<ApiResponse<Page<AuditEntryDto>>> audit(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        CallerIdentity.requireBankWork();
        return ResponseEntity.ok(ApiResponse.<Page<AuditEntryDto>>builder()
                .success(true)
                .message("Loan audit entries")
                .data(loanAuditTrail.search(action, actor, from, to, page, size))
                .build());
    }
}
