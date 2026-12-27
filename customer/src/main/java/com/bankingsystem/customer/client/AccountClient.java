package com.bankingsystem.customer.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.customer.client.fallback.AccountClientFallback;
import com.bankingsystem.customer.dto.AccountDto;

@FeignClient(name = "account-service", fallback = AccountClientFallback.class)
public interface AccountClient {

    @GetMapping("/api/v1/accounts/{id}")
    ApiResponse<AccountDto> getAccountById(@PathVariable Long id);
}
