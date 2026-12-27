package com.bankingsystem.transaction.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.transaction.dto.TransferLimitResponse;
import com.bankingsystem.transaction.dto.UpdateTransferLimitsRequest;
import com.bankingsystem.transaction.service.TransferLimitService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** The customer's own transfer ceilings: what they are, what is left, and setting them. */
@RestController
@RequestMapping("/api/v1/transfer-limits")
@RequiredArgsConstructor
public class TransferLimitController {

    private final TransferLimitService transferLimitService;

    @GetMapping
    public ResponseEntity<ApiResponse<TransferLimitResponse>> view() {
        return ResponseEntity.ok(ApiResponse.<TransferLimitResponse>builder()
                .success(true)
                .message("Transfer limits fetched")
                .data(transferLimitService.view())
                .build());
    }

    @PutMapping
    public ResponseEntity<ApiResponse<TransferLimitResponse>> update(
            @Valid @RequestBody UpdateTransferLimitsRequest request) {
        return ResponseEntity.ok(ApiResponse.<TransferLimitResponse>builder()
                .success(true)
                .message("Transfer limits saved")
                .data(transferLimitService.set(request.getDailyLimit(), request.getMonthlyLimit(),
                        request.getConfirmTransfers()))
                .build());
    }
}
