package com.bankingsystem.admin.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.admin.service.AdminOverview;
import com.bankingsystem.contract.ApiResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminSummaryController {

    private final AdminOverview adminOverview;

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<AdminOverview.Summary>> summary() {
        return ResponseEntity.ok(ApiResponse.<AdminOverview.Summary>builder()
                .success(true)
                .message("Bank figures")
                .data(adminOverview.read())
                .build());
    }
}
