package com.bankingsystem.transaction.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.transaction.dto.CreateStandingOrderRequest;
import com.bankingsystem.transaction.entity.StandingOrder;
import com.bankingsystem.transaction.service.StandingOrderService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/standing-orders")
@RequiredArgsConstructor
public class StandingOrderController {

    private final StandingOrderService standingOrderService;

    @PostMapping
    public ResponseEntity<ApiResponse<StandingOrder>> create(@Valid @RequestBody CreateStandingOrderRequest request) {
        StandingOrder created = standingOrderService.create(
                request.getFromAccountId(),
                request.getToAccountId(),
                request.getAmount(),
                request.getDescription(),
                request.getFrequency(),
                request.getFirstExecutionDate());
        return ResponseEntity.ok(ApiResponse.<StandingOrder>builder()
                .success(true)
                .message("Standing order created")
                .data(created)
                .build());
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<StandingOrder>>> list() {
        return ResponseEntity.ok(ApiResponse.<List<StandingOrder>>builder()
                .success(true)
                .message("Standing orders fetched")
                .data(standingOrderService.list())
                .build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> cancel(@PathVariable Long id) {
        standingOrderService.cancel(id);
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Standing order cancelled")
                .build());
    }
}
