package com.bankingsystem.account.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.account.dto.AccountDto;
import com.bankingsystem.account.dto.CreateAccountRequest;
import com.bankingsystem.account.service.AccountService;
import com.bankingsystem.contract.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * A customer asking the bank for another account. The request becomes an account in the review
 * queue rather than an account they can use, because the bank decides.
 */
@RestController
@RequestMapping("/api/v1/accounts")
@RequiredArgsConstructor
public class AccountRequestController {

    private final AccountService accountService;

    @PostMapping("/requests")
    public ResponseEntity<ApiResponse<AccountDto>> requestOpening(@Valid @RequestBody CreateAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.<AccountDto>builder()
                .success(true)
                .message("Request received; the bank will review it")
                .data(accountService.requestOpening(request))
                .build());
    }
}
