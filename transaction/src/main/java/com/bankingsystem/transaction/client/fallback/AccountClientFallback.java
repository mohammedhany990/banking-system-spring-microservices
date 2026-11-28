package com.bankingsystem.transaction.client.fallback;

import com.bankingsystem.transaction.client.AccountClient;
import com.bankingsystem.transaction.dto.AmountRequest;
import com.bankingsystem.transaction.dto.BankAccountDto;
import com.bankingsystem.transaction.helper.ApiResponse;
import org.springframework.stereotype.Component;

@Component
public class AccountClientFallback implements AccountClient {

    @Override
    public ApiResponse<BankAccountDto> getAccountById(Long id) {
        return unavailable();
    }

    @Override
    public ApiResponse<BankAccountDto> resolve(String accountNumber) {
        return unavailable();
    }

    @Override
    public ApiResponse<BankAccountDto> debit(Long id, AmountRequest request) {
        return unavailable();
    }

    @Override
    public ApiResponse<BankAccountDto> credit(Long id, AmountRequest request) {
        return unavailable();
    }

    private ApiResponse<BankAccountDto> unavailable() {
        return ApiResponse.<BankAccountDto>builder()
                .success(false)
                .message("Account service is unavailable")
                .build();
    }
}
