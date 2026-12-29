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

import com.bankingsystem.admin.client.AccountAdminClient;
import com.bankingsystem.admin.dto.AccountApplicationView;
import com.bankingsystem.admin.dto.DecisionRequest;
import com.bankingsystem.admin.service.AdminActions;
import com.bankingsystem.admin.service.AdminGate;
import com.bankingsystem.contract.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/account-applications")
@RequiredArgsConstructor
public class AdminRequestController {

    private final AccountAdminClient accountAdminClient;
    private final AdminActions adminActions;

    @GetMapping
    public ResponseEntity<ApiResponse<List<AccountApplicationView>>> queue(
            @RequestParam(required = false) String status) {
        AdminGate.require();
        ApiResponse<List<AccountApplicationView>> answer = accountAdminClient.applications(status);
        return ResponseEntity.ok(ApiResponse.<List<AccountApplicationView>>builder()
                .success(true)
                .message("Account applications")
                .data(answer.getData())
                .build());
    }

    @PostMapping("/{applicationId}/review")
    public ResponseEntity<ApiResponse<AccountApplicationView>> startReview(@PathVariable Long applicationId) {
        return ResponseEntity.ok(ApiResponse.<AccountApplicationView>builder()
                .success(true)
                .message("Review started")
                .data(adminActions.startAccountApplicationReview(applicationId))
                .build());
    }

    @PostMapping("/{applicationId}/decision")
    public ResponseEntity<ApiResponse<AccountApplicationView>> decide(@PathVariable Long applicationId,
            @Valid @RequestBody DecisionRequest request) {
        return ResponseEntity.ok(ApiResponse.<AccountApplicationView>builder()
                .success(true)
                .message("Decision recorded")
                .data(adminActions.decideAccountApplication(applicationId, request))
                .build());
    }
}
