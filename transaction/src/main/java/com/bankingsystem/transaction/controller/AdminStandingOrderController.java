package com.bankingsystem.transaction.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.service.StandingOrderService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/standing-orders")
@RequiredArgsConstructor
public class AdminStandingOrderController {

    private final StandingOrderService standingOrderService;

    @PostMapping("/run-due")
    public ResponseEntity<ApiResponse<Integer>> runDue() {
        CallerIdentity.requireBankWork();
        return ResponseEntity.ok(ApiResponse.<Integer>builder()
                .success(true)
                .message("Due standing orders run")
                .data(standingOrderService.executeDueAsBank())
                .build());
    }
}
