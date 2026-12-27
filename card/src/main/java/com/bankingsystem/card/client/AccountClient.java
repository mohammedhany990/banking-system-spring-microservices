package com.bankingsystem.card.client;


import com.bankingsystem.card.client.fallback.AccountClientFallback;
import com.bankingsystem.card.dto.AccountDto;
import com.bankingsystem.contract.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "account-service", fallback = AccountClientFallback.class)
public interface AccountClient {

    @GetMapping("/api/v1/accounts/{id}")
    ApiResponse<AccountDto> getAccountById(@PathVariable Long id);
}