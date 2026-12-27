package com.bankingsystem.admin.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.admin.client.AccountAdminClient;
import com.bankingsystem.admin.dto.AccountView;
import com.bankingsystem.admin.dto.DecisionRequest;
import com.bankingsystem.admin.service.AdminActions;
import com.bankingsystem.admin.service.AdminGate;
import com.bankingsystem.contract.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/account-requests")
@RequiredArgsConstructor
public class AdminRequestController {

    private final AccountAdminClient accountAdminClient;
    private final AdminActions adminActions;

    @GetMapping
    public ResponseEntity<ApiResponse<List<AccountView>>> pending() {
        AdminGate.require();
        ApiResponse<List<AccountView>> answer = accountAdminClient.pendingRequests();
        return ResponseEntity.ok(ApiResponse.<List<AccountView>>builder()
                .success(true)
                .message("Account opening requests")
                .data(answer.getData())
                .build());
    }

    @PostMapping("/{accountId}/decision")
    public ResponseEntity<ApiResponse<AccountView>> decide(@PathVariable Long accountId,
            @Valid @RequestBody DecisionRequest request) {
        return ResponseEntity.ok(ApiResponse.<AccountView>builder()
                .success(true)
                .message("Decision recorded")
                .data(adminActions.decideAccountOpening(accountId, request))
                .build());
    }
}
