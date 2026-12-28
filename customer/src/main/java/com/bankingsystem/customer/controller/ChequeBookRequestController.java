package com.bankingsystem.customer.controller;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.customer.dto.ChequeBookRequestDto;
import com.bankingsystem.customer.dto.CreateChequeBookRequest;
import com.bankingsystem.customer.dto.DecisionRequest;
import com.bankingsystem.customer.service.ChequeBookService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/cheque-book-requests")
@RequiredArgsConstructor
public class ChequeBookRequestController {

    private final ChequeBookService chequeBookService;

    @PostMapping
    public ResponseEntity<ApiResponse<ChequeBookRequestDto>> submit(
            @Valid @RequestBody CreateChequeBookRequest request,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(chequeBookService.submit(request, acceptLanguage)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ChequeBookRequestDto>>> mine() {
        return ResponseEntity.ok(ApiResponse.ok(chequeBookService.mine()));
    }

    @PutMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<ChequeBookRequestDto>> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(chequeBookService.cancel(id)));
    }

    @PutMapping("/{id}/approve")
    public ResponseEntity<ApiResponse<ChequeBookRequestDto>> approve(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(chequeBookService.approve(id)));
    }

    @PutMapping("/{id}/issue")
    public ResponseEntity<ApiResponse<ChequeBookRequestDto>> issue(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(chequeBookService.issue(id)));
    }

    @PutMapping("/{id}/reject")
    public ResponseEntity<ApiResponse<ChequeBookRequestDto>> reject(@PathVariable Long id,
            @Valid @RequestBody(required = false) DecisionRequest decision) {
        return ResponseEntity.ok(ApiResponse.ok(
                chequeBookService.reject(id, decision == null ? null : decision.getReason())));
    }
}
