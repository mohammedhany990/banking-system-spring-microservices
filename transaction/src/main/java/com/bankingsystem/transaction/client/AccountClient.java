package com.bankingsystem.transaction.client;

import com.bankingsystem.transaction.client.fallback.AccountClientFallback;
import com.bankingsystem.transaction.dto.AmountRequest;
import com.bankingsystem.transaction.dto.BankAccountDto;
import com.bankingsystem.transaction.helper.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "bank-account-service", fallback = AccountClientFallback.class)
public interface AccountClient {

    @GetMapping("/api/v1/bank-accounts/{id}")
    ApiResponse<BankAccountDto> getAccountById(@PathVariable Long id);

    @GetMapping("/api/v1/bank-accounts/resolve/{accountNumber}")
    ApiResponse<BankAccountDto> resolve(@PathVariable String accountNumber);

    @PostMapping("/api/v1/bank-accounts/{id}/debit")
    ApiResponse<BankAccountDto> debit(@PathVariable Long id, @Valid @RequestBody AmountRequest request);

    @PostMapping("/api/v1/bank-accounts/{id}/credit")
    ApiResponse<BankAccountDto> credit(@PathVariable Long id, @Valid @RequestBody AmountRequest request);
}
