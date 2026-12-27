package com.bankingsystem.transaction.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.transaction.dto.CreateScheduledTransferRequest;
import com.bankingsystem.transaction.dto.ScheduledTransferResponse;
import com.bankingsystem.transaction.entity.ScheduledTransfer;
import com.bankingsystem.transaction.service.ScheduledTransferService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Transfers the customer dated for later. */
@RestController
@RequestMapping("/api/v1/scheduled-transfers")
@RequiredArgsConstructor
public class ScheduledTransferController {

    private final ScheduledTransferService scheduledTransferService;

    @PostMapping
    public ResponseEntity<ApiResponse<ScheduledTransferResponse>> create(
            @Valid @RequestBody CreateScheduledTransferRequest request) {
        ScheduledTransfer created = scheduledTransferService.create(request.getFromAccountId(),
                request.getToAccountNumber(), request.getAmount(), request.getDescription(),
                request.getExecuteOn());
        return ResponseEntity.ok(ApiResponse.<ScheduledTransferResponse>builder()
                .success(true)
                .message("Transfer scheduled")
                .data(ScheduledTransferResponse.of(created))
                .build());
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ScheduledTransferResponse>>> list() {
        return ResponseEntity.ok(ApiResponse.<List<ScheduledTransferResponse>>builder()
                .success(true)
                .message("Scheduled transfers fetched")
                .data(scheduledTransferService.list().stream().map(ScheduledTransferResponse::of).toList())
                .build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> cancel(@PathVariable Long id) {
        scheduledTransferService.cancel(id);
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Scheduled transfer cancelled")
                .build());
    }
}
