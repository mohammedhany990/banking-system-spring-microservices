package com.bankingsystem.account.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.account.dto.AccountApplicationDto;
import com.bankingsystem.account.dto.AccountApplicationRequest;
import com.bankingsystem.account.service.AccountApplicationService;
import com.bankingsystem.contract.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/accounts/applications")
@RequiredArgsConstructor
public class AccountApplicationController {

    private final AccountApplicationService accountApplicationService;

    @PostMapping
    public ResponseEntity<ApiResponse<AccountApplicationDto>> apply(
            @Valid @RequestBody AccountApplicationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.<AccountApplicationDto>builder()
                .success(true)
                .message("Application received; the bank will review it")
                .data(accountApplicationService.submit(request))
                .build());
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<AccountApplicationDto>>> mine() {
        return ResponseEntity.ok(ApiResponse.<List<AccountApplicationDto>>builder()
                .success(true)
                .message("Your account applications")
                .data(accountApplicationService.mine())
                .build());
    }
}
