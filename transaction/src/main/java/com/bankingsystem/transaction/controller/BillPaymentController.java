package com.bankingsystem.transaction.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.transaction.dto.BillersResponse;
import com.bankingsystem.transaction.dto.CreateBillPaymentRequest;
import com.bankingsystem.transaction.entity.BillPayment;
import com.bankingsystem.transaction.service.BillPaymentService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class BillPaymentController {

    private final BillPaymentService billPaymentService;

    @GetMapping("/billers")
    public ResponseEntity<ApiResponse<BillersResponse>> billers() {
        return ResponseEntity.ok(ApiResponse.<BillersResponse>builder()
                .success(true)
                .message("Billers fetched")
                .data(billPaymentService.billers())
                .build());
    }

    @PostMapping("/bill-payments")
    public ResponseEntity<ApiResponse<BillPayment>> pay(
            @Valid @RequestBody CreateBillPaymentRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        BillPayment payment = billPaymentService.pay(
                request.getAccountId(),
                request.getBillerCode(),
                request.getBillReference(),
                request.getAmount(),
                idempotencyKey);
        return ResponseEntity.ok(ApiResponse.<BillPayment>builder()
                .success(true)
                .message("Bill paid successfully")
                .data(payment)
                .build());
    }

    @GetMapping("/bill-payments")
    public ResponseEntity<ApiResponse<List<BillPayment>>> list() {
        return ResponseEntity.ok(ApiResponse.<List<BillPayment>>builder()
                .success(true)
                .message("Bill payments fetched")
                .data(billPaymentService.list())
                .build());
    }
}
