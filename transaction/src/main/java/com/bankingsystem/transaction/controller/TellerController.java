package com.bankingsystem.transaction.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.PageResponse;
import com.bankingsystem.transaction.dto.TellerDepositReversalRequest;
import com.bankingsystem.transaction.dto.TellerDepositRequest;
import com.bankingsystem.transaction.dto.TellerDepositView;
import com.bankingsystem.transaction.dto.TellerWithdrawalRequest;
import com.bankingsystem.transaction.dto.TellerWithdrawalView;
import com.bankingsystem.transaction.dto.TreasurySnapshot;
import com.bankingsystem.transaction.service.TellerDepositService;
import com.bankingsystem.transaction.service.TellerWithdrawalService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/teller")
@RequiredArgsConstructor
public class TellerController {

    private final TellerDepositService tellerDepositService;
    private final TellerWithdrawalService tellerWithdrawalService;

    @PostMapping("/deposits")
    public ResponseEntity<ApiResponse<TellerDepositView>> deposit(
            @Valid @RequestBody TellerDepositRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.ok(ApiResponse.<TellerDepositView>builder()
                .success(true)
                .message("Deposit posted")
                .data(tellerDepositService.deposit(request, idempotencyKey))
                .build());
    }

    @GetMapping("/withdrawals")
    public ResponseEntity<ApiResponse<PageResponse<TellerWithdrawalView>>> withdrawals(
            @RequestParam(required = false) Long accountId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.<PageResponse<TellerWithdrawalView>>builder()
                .success(true)
                .message("Withdrawals")
                .data(tellerWithdrawalService.withdrawals(accountId, page, size))
                .build());
    }

    @PostMapping("/withdrawals")
    public ResponseEntity<ApiResponse<TellerWithdrawalView>> withdraw(
            @Valid @RequestBody TellerWithdrawalRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.ok(ApiResponse.<TellerWithdrawalView>builder()
                .success(true)
                .message("Withdrawal posted")
                .data(tellerWithdrawalService.withdraw(request, idempotencyKey))
                .build());
    }

    @PostMapping("/deposits/{transactionId}/reversal")
    public ResponseEntity<ApiResponse<TellerDepositView>> reverse(
            @PathVariable Long transactionId,
            @Valid @RequestBody TellerDepositReversalRequest request) {
        return ResponseEntity.ok(ApiResponse.<TellerDepositView>builder()
                .success(true)
                .message("Reversal posted")
                .data(tellerDepositService.reverse(transactionId, request))
                .build());
    }

    @GetMapping("/deposits")
    public ResponseEntity<ApiResponse<PageResponse<TellerDepositView>>> deposits(
            @RequestParam(required = false) Long accountId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.<PageResponse<TellerDepositView>>builder()
                .success(true)
                .message("Deposits")
                .data(tellerDepositService.deposits(accountId, page, size))
                .build());
    }

    @GetMapping("/treasury")
    public ResponseEntity<ApiResponse<TreasurySnapshot>> treasury() {
        return ResponseEntity.ok(ApiResponse.<TreasurySnapshot>builder()
                .success(true)
                .message("Treasury")
                .data(tellerDepositService.treasury())
                .build());
    }
}
