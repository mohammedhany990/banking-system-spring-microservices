package com.bankingsystem.transaction.client.fallback;

import java.util.List;

import com.bankingsystem.transaction.client.AccountClient;
import com.bankingsystem.transaction.dto.AmountRequest;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.contract.ApiResponse;
import org.springframework.stereotype.Component;

@Component
public class AccountClientFallback implements AccountClient {

    @Override
    public ApiResponse<AccountDto> getAccountById(Long id) {
        return unavailable();
    }

    @Override
    public ApiResponse<List<AccountDto>> byCustomer(Long customerId) {
        return ApiResponse.<List<AccountDto>>builder()
                .success(false)
                .message("Account service is unavailable")
                .build();
    }

    @Override
    public ApiResponse<AccountDto> resolveDirectory(String accountNumber) {
        return unavailable();
    }

    @Override
    public ApiResponse<AccountDto> debit(Long id, AmountRequest request) {
        return unavailable();
    }

    @Override
    public ApiResponse<AccountDto> internalCredit(Long id, AmountRequest request, String serviceToken) {
        return unavailable();
    }

    @Override
    public ApiResponse<Long> internalOwner(Long id, String serviceToken) {
        return ApiResponse.<Long>builder()
                .success(false)
                .message("Account service is unavailable")
                .build();
    }

    @Override
    public ApiResponse<AccountDto> credit(Long id, AmountRequest request) {
        return unavailable();
    }

    private ApiResponse<AccountDto> unavailable() {
        return ApiResponse.<AccountDto>builder()
                .success(false)
                .message("Account service is unavailable")
                .build();
    }
}
