package com.bankingsystem.admin.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.admin.client.AccountAdminClient;
import com.bankingsystem.admin.client.TellerClient;
import com.bankingsystem.admin.dto.AccountView;
import com.bankingsystem.admin.dto.TellerDepositRequest;
import com.bankingsystem.admin.dto.TellerDepositView;
import com.bankingsystem.admin.dto.TellerPage;
import com.bankingsystem.admin.dto.TellerReversalRequest;
import com.bankingsystem.admin.dto.TellerWithdrawalRequest;
import com.bankingsystem.admin.dto.TellerWithdrawalPage;
import com.bankingsystem.admin.dto.TellerWithdrawalView;
import com.bankingsystem.admin.dto.TreasurySnapshot;
import com.bankingsystem.admin.service.AdminActions;
import com.bankingsystem.admin.service.AdminGate;
import com.bankingsystem.contract.ApiResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/teller")
@RequiredArgsConstructor
public class AdminTellerController {

    private final TellerClient tellerClient;
    private final AccountAdminClient accountAdminClient;
    private final AdminActions adminActions;

    @GetMapping("/accounts")
    public ResponseEntity<ApiResponse<AccountView>> account(@RequestParam String accountNumber) {
        AdminGate.require();
        return ResponseEntity.ok(ApiResponse.<AccountView>builder()
                .success(true)
                .message("Account")
                .data(accountAdminClient.lookup(accountNumber).getData())
                .build());
    }

    @PostMapping("/deposits")
    public ResponseEntity<ApiResponse<TellerDepositView>> deposit(
            @RequestBody TellerDepositRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.ok(ApiResponse.<TellerDepositView>builder()
                .success(true)
                .message("Deposit posted")
                .data(adminActions.postTellerDeposit(request, idempotencyKey))
                .build());
    }

    @GetMapping("/withdrawals")
    public ResponseEntity<ApiResponse<TellerWithdrawalPage>> withdrawals(
            @RequestParam(required = false) Long accountId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AdminGate.require();
        return ResponseEntity.ok(ApiResponse.<TellerWithdrawalPage>builder()
                .success(true)
                .message("Withdrawals")
                .data(tellerClient.withdrawals(accountId, page, size).getData())
                .build());
    }

    @PostMapping("/withdrawals")
    public ResponseEntity<ApiResponse<TellerWithdrawalView>> withdraw(
            @RequestBody TellerWithdrawalRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.ok(ApiResponse.<TellerWithdrawalView>builder()
                .success(true)
                .message("Withdrawal posted")
                .data(adminActions.postTellerWithdrawal(request, idempotencyKey))
                .build());
    }

    @PostMapping("/deposits/{transactionId}/reversal")
    public ResponseEntity<ApiResponse<TellerDepositView>> reverse(@PathVariable Long transactionId,
            @RequestBody TellerReversalRequest request) {
        return ResponseEntity.ok(ApiResponse.<TellerDepositView>builder()
                .success(true)
                .message("Reversal posted")
                .data(adminActions.reverseTellerDeposit(transactionId, request))
                .build());
    }

    @GetMapping("/deposits")
    public ResponseEntity<ApiResponse<TellerPage>> deposits(
            @RequestParam(required = false) Long accountId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AdminGate.require();
        return ResponseEntity.ok(ApiResponse.<TellerPage>builder()
                .success(true)
                .message("Deposits")
                .data(tellerClient.deposits(accountId, page, size).getData())
                .build());
    }

    @GetMapping("/treasury")
    public ResponseEntity<ApiResponse<TreasurySnapshot>> treasury() {
        AdminGate.require();
        return ResponseEntity.ok(ApiResponse.<TreasurySnapshot>builder()
                .success(true)
                .message("Treasury")
                .data(tellerClient.treasury().getData())
                .build());
    }
}
