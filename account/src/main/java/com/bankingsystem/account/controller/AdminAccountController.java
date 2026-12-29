package com.bankingsystem.account.controller;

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

import com.bankingsystem.account.dto.AccountApplicationDto;
import com.bankingsystem.account.dto.AccountDto;
import com.bankingsystem.account.dto.ApplicationDecisionRequest;
import com.bankingsystem.account.dto.AccountStateRequest;
import com.bankingsystem.account.dto.AccountSummaryDto;
import com.bankingsystem.account.service.AccountApplicationService;
import com.bankingsystem.account.service.AccountAuditTrail;
import com.bankingsystem.account.service.AdminAccountService;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.AuditEntryDto;

import jakarta.validation.Valid;
import com.bankingsystem.account.helper.CallerIdentity;

import lombok.RequiredArgsConstructor;

/**
 * The account half of the admin area. Every method reaches the service, which refuses a caller
 * whose verified token is not an administrator, so a customer token gets a 403 here even if it
 * came through the gateway.
 */
@RestController
@RequestMapping("/api/v1/admin/accounts")
@RequiredArgsConstructor
public class AdminAccountController {

    private final AdminAccountService adminAccountService;
    private final AccountApplicationService accountApplicationService;
    private final AccountAuditTrail accountAuditTrail;

    @GetMapping("/applications")
    public ResponseEntity<ApiResponse<List<AccountApplicationDto>>> applications(
            @RequestParam(required = false) String status) {
        CallerIdentity.requireAdmin();
        return ResponseEntity.ok(ApiResponse.<List<AccountApplicationDto>>builder()
                .success(true)
                .message("Account applications")
                .data(accountApplicationService.queue(status))
                .build());
    }

    @PostMapping("/applications/{applicationId}/review")
    public ResponseEntity<ApiResponse<AccountApplicationDto>> startReview(@PathVariable Long applicationId) {
        CallerIdentity.requireAdmin();
        return ResponseEntity.ok(ApiResponse.<AccountApplicationDto>builder()
                .success(true)
                .message("Review started")
                .data(accountApplicationService.startReview(applicationId))
                .build());
    }

    @PostMapping("/applications/{applicationId}/decision")
    public ResponseEntity<ApiResponse<AccountApplicationDto>> decide(@PathVariable Long applicationId,
            @Valid @RequestBody ApplicationDecisionRequest request) {
        CallerIdentity.requireAdmin();
        return ResponseEntity.ok(ApiResponse.<AccountApplicationDto>builder()
                .success(true)
                .message("Decision recorded")
                .data(accountApplicationService.decide(applicationId, Boolean.TRUE.equals(request.getApproved()),
                        request.getReason()))
                .build());
    }

    @GetMapping("/lookup")
    public ResponseEntity<ApiResponse<AccountDto>> lookup(@RequestParam String accountNumber) {
        CallerIdentity.requireBankWork();
        return ResponseEntity.ok(ApiResponse.<AccountDto>builder()
                .success(true)
                .message("Account")
                .data(adminAccountService.byNumber(accountNumber))
                .build());
    }

    @GetMapping("/customer/{customerId}")
    public ResponseEntity<ApiResponse<List<AccountDto>>> accountsOfCustomer(@PathVariable Long customerId) {
        CallerIdentity.requireBankWork();
        return ResponseEntity.ok(ApiResponse.<List<AccountDto>>builder()
                .success(true)
                .message("Customer accounts")
                .data(adminAccountService.accountsOfCustomer(customerId))
                .build());
    }

    @PostMapping("/customer/{customerId}/freeze")
    public ResponseEntity<ApiResponse<List<AccountDto>>> freeze(@PathVariable Long customerId,
            @Valid @RequestBody AccountStateRequest request) {
        CallerIdentity.requireBankWork();
        return ResponseEntity.ok(ApiResponse.<List<AccountDto>>builder()
                .success(true)
                .message("Accounts frozen")
                .data(adminAccountService.freezeCustomerAccounts(customerId, request.getReason()))
                .build());
    }

    @PostMapping("/customer/{customerId}/reactivate")
    public ResponseEntity<ApiResponse<List<AccountDto>>> reactivate(@PathVariable Long customerId,
            @Valid @RequestBody AccountStateRequest request) {
        CallerIdentity.requireBankWork();
        return ResponseEntity.ok(ApiResponse.<List<AccountDto>>builder()
                .success(true)
                .message("Accounts reactivated")
                .data(adminAccountService.reactivateCustomerAccounts(customerId, request.getReason()))
                .build());
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<AccountSummaryDto>> summary() {
        CallerIdentity.requireBankWork();
        return ResponseEntity.ok(ApiResponse.<AccountSummaryDto>builder()
                .success(true)
                .message("Bank figures")
                .data(adminAccountService.summary())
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
                .message("Account audit entries")
                .data(accountAuditTrail.search(action, actor, from, to, page, size))
                .build());
    }
}
