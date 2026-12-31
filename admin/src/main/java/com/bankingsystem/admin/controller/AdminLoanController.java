package com.bankingsystem.admin.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.admin.dto.DecisionRequest;
import com.bankingsystem.admin.dto.LoanApplicationView;
import com.bankingsystem.admin.dto.LoanView;
import com.bankingsystem.admin.service.AdminActions;
import com.bankingsystem.contract.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/loans")
@RequiredArgsConstructor
public class AdminLoanController {

    private final AdminActions adminActions;

    @GetMapping
    public ResponseEntity<ApiResponse<List<LoanApplicationView>>> applications(
            @RequestParam(defaultValue = "PENDING") String status) {
        return ResponseEntity.ok(ApiResponse.<List<LoanApplicationView>>builder()
                .success(true)
                .message("Loan applications")
                .data(adminActions.loans(status))
                .build());
    }

    @PostMapping("/{loanId}/decision")
    public ResponseEntity<ApiResponse<LoanView>> decide(@PathVariable Long loanId,
            @Valid @RequestBody DecisionRequest request) {
        return ResponseEntity.ok(ApiResponse.<LoanView>builder()
                .success(true)
                .message("Decision recorded")
                .data(adminActions.decideLoan(loanId, request))
                .build());
    }
}
