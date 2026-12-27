package com.bankingsystem.customer.client.fallback;

import org.springframework.stereotype.Component;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.customer.client.AccountClient;
import com.bankingsystem.customer.dto.AccountDto;

@Component
public class AccountClientFallback implements AccountClient {

    @Override
    public ApiResponse<AccountDto> getAccountById(Long id) {
        return ApiResponse.<AccountDto>builder()
                .success(false)
                .message("The account service is unavailable")
                .data(null)
                .build();
    }
}
