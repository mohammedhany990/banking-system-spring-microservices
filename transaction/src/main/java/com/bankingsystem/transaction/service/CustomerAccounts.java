package com.bankingsystem.transaction.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.transaction.client.AccountClient;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.exception.TransferException;

import lombok.RequiredArgsConstructor;

/**
 * The accounts a customer holds, read from the service that owns them. Two features need the
 * same answer, so it is asked for in one place: what a customer sent today, and what they sent
 * or received over time.
 */
@Service
@RequiredArgsConstructor
public class CustomerAccounts {

    private final AccountClient accountClient;

    public List<AccountDto> of(Long customerId) {
        ApiResponse<List<AccountDto>> response = accountClient.byCustomer(customerId);
        List<AccountDto> accounts = response == null ? null : response.getData();
        if (accounts == null) {
            throw new TransferException("Your accounts could not be read");
        }
        return accounts;
    }

    public List<Long> idsOf(Long customerId) {
        return of(customerId).stream().map(AccountDto::getId).toList();
    }
}
