package com.bankingsystem.user.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.user.dto.UpdateSignInAddressRequest;
import com.bankingsystem.user.service.UserService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/internal/customers")
@RequiredArgsConstructor
public class InternalCustomerController {

    private final UserService userService;

    @PutMapping("/{customerId}/email")
    public ResponseEntity<ApiResponse<Void>> updateSignInAddress(@PathVariable Long customerId,
            @Valid @RequestBody UpdateSignInAddressRequest request) {
        userService.updateSignInAddress(customerId, request.getEmail());
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Sign-in address updated")
                .data(null)
                .build());
    }
}
