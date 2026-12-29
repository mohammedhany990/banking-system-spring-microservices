package com.bankingsystem.transaction.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.PageResponse;
import com.bankingsystem.transaction.dto.TransactionResponse;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.service.TransactionService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/transactions")
@RequiredArgsConstructor
public class AdminTransactionController {

    private final TransactionService transactionService;

    @GetMapping("/account/{accountId}")
    public ResponseEntity<ApiResponse<PageResponse<TransactionResponse>>> accountHistory(
            @PathVariable Long accountId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        CallerIdentity.requireBankWork();
        return ResponseEntity.ok(ApiResponse.<PageResponse<TransactionResponse>>builder()
                .success(true)
                .message("Account movements")
                .data(transactionService.searchAccountHistoryForStaff(accountId, page, size))
                .build());
    }
}
