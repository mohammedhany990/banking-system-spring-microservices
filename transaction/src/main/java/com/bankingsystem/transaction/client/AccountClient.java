package com.bankingsystem.transaction.client;

import com.bankingsystem.transaction.client.fallback.AccountClientFallback;
import java.util.List;

import com.bankingsystem.transaction.dto.AmountRequest;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.InternalCall;
import jakarta.validation.Valid;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "account-service", fallback = AccountClientFallback.class)
public interface AccountClient {

    @GetMapping("/api/v1/accounts/{id}")
    ApiResponse<AccountDto> getAccountById(@PathVariable Long id);

    @GetMapping("/api/v1/accounts/customer/{customerId}")
    ApiResponse<List<AccountDto>> byCustomer(@PathVariable Long customerId);

    @GetMapping("/api/v1/accounts/resolve/{accountNumber}")
    ApiResponse<AccountDto> resolve(@PathVariable String accountNumber);

    @PostMapping("/api/v1/accounts/{id}/debit")
    ApiResponse<AccountDto> debit(@PathVariable Long id, @Valid @RequestBody AmountRequest request);

    @PostMapping("/api/v1/accounts/{id}/credit")
    ApiResponse<AccountDto> credit(@PathVariable Long id, @Valid @RequestBody AmountRequest request);

    /** Whose account this is, for the bank's own work, with the bank's own credential. */
    @GetMapping("/api/v1/accounts/{id}/internal-owner")
    ApiResponse<Long> internalOwner(@PathVariable Long id, @RequestHeader(InternalCall.HEADER) String serviceToken);

    /** The receiving side of a transfer: the bank's own credential, checked by the account service. */
    @PostMapping("/api/v1/accounts/{id}/internal-credit")
    ApiResponse<AccountDto> internalCredit(@PathVariable Long id, @Valid @RequestBody AmountRequest request,
            @RequestHeader(InternalCall.HEADER) String serviceToken);
}
