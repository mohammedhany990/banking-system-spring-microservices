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
import com.bankingsystem.transaction.dto.CreateBeneficiaryRequest;
import com.bankingsystem.transaction.entity.Beneficiary;
import com.bankingsystem.transaction.service.BeneficiaryService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/beneficiaries")
@RequiredArgsConstructor
public class BeneficiaryController {

    private final BeneficiaryService beneficiaryService;

    @PostMapping
    public ResponseEntity<ApiResponse<Beneficiary>> add(@Valid @RequestBody CreateBeneficiaryRequest request) {
        Beneficiary saved = beneficiaryService.add(request.getAccountNumber(), request.getNickname());
        return ResponseEntity.ok(ApiResponse.<Beneficiary>builder()
                .success(true)
                .message("Beneficiary added")
                .data(saved)
                .build());
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<Beneficiary>>> list() {
        return ResponseEntity.ok(ApiResponse.<List<Beneficiary>>builder()
                .success(true)
                .message("Beneficiaries fetched")
                .data(beneficiaryService.list())
                .build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> remove(@PathVariable Long id) {
        beneficiaryService.remove(id);
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Beneficiary removed")
                .build());
    }
}
