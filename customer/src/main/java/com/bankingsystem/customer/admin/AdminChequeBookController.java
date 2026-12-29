package com.bankingsystem.customer.admin;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.customer.dto.ChequeBookRequestDto;
import com.bankingsystem.customer.dto.DecisionRequest;
import com.bankingsystem.customer.service.ChequeBookService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/cheque-book-requests")
@RequiredArgsConstructor
public class AdminChequeBookController {

    private final ChequeBookService chequeBookService;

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
            @RequestBody(required = false) DecisionRequest decision) {
        return ResponseEntity.ok(ApiResponse.ok(
                chequeBookService.reject(id, decision == null ? null : decision.getReason())));
    }
}
