package com.bankingsystem.transaction.helper;

import java.math.BigDecimal;

import org.springframework.stereotype.Component;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.InternalCallToken;
import com.bankingsystem.transaction.client.AccountClient;
import com.bankingsystem.transaction.client.CustomerClient;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.AmountRequest;
import com.bankingsystem.transaction.dto.CustomerDto;
import com.bankingsystem.transaction.exception.ForbiddenOperationException;
import com.bankingsystem.transaction.exception.InsufficientBalanceException;
import com.bankingsystem.transaction.exception.InvalidTransactionException;

import feign.FeignException;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class BankMoney {

    private final AccountClient accountClient;
    private final CustomerClient customerClient;
    private final InternalCallToken internalCallToken;

    public AccountDto account(Long accountId) {
        try {
            ApiResponse<AccountDto> response = accountClient.getAccountById(accountId);
            if (response == null || !response.isSuccess() || response.getData() == null) {
                throw new InvalidTransactionException("Account not found for id: " + accountId);
            }
            return response.getData();
        } catch (FeignException.NotFound e) {
            throw new InvalidTransactionException("Account not found for id: " + accountId);
        } catch (FeignException.Forbidden e) {
            throw new ForbiddenOperationException("You do not have access to this account");
        } catch (FeignException e) {
            throw new IllegalStateException("Account service is unavailable");
        }
    }

    public AccountDto accountByNumber(String accountNumber) {
        try {
            ApiResponse<AccountDto> response = accountClient.resolveDirectory(accountNumber);
            AccountDto account = response == null ? null : response.getData();
            if (account == null) {
                throw new InvalidTransactionException("No account matches that number");
            }
            return account;
        } catch (FeignException.NotFound e) {
            throw new InvalidTransactionException("No account matches that number");
        }
    }

    public CustomerDto customer(Long customerId) {
        ApiResponse<CustomerDto> response = customerClient.getCustomerById(customerId);
        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new InvalidTransactionException("Customer not found for id: " + customerId);
        }
        return response.getData();
    }

    public AccountDto credit(Long accountId, BigDecimal amount) {
        try {
            ApiResponse<AccountDto> response = accountClient.internalCredit(accountId, new AmountRequest(amount),
                    internalCallToken.value());
            if (response == null || !response.isSuccess() || response.getData() == null) {
                throw new IllegalStateException("The account service answered without the account " + accountId);
            }
            return response.getData();
        } catch (FeignException.Forbidden e) {
            throw new ForbiddenOperationException("You do not have access to this account");
        } catch (FeignException e) {
            throw new IllegalStateException("The account service answered " + e.status()
                    + " for account " + accountId + ": " + e.contentUTF8(), e);
        }
    }

    public AccountDto debit(Long accountId, BigDecimal amount) {
        try {
            ApiResponse<AccountDto> response = accountClient.debit(accountId, new AmountRequest(amount));
            if (response == null || !response.isSuccess() || response.getData() == null) {
                throw new IllegalStateException("The account service answered without the account " + accountId);
            }
            return response.getData();
        } catch (FeignException.UnprocessableEntity e) {
            throw new InsufficientBalanceException("Insufficient balance");
        } catch (FeignException.Forbidden e) {
            throw new InvalidTransactionException("The account service refused to move money on account "
                    + accountId + " for this caller");
        } catch (FeignException e) {
            throw new IllegalStateException("The account service answered " + e.status()
                    + " for account " + accountId + ": " + e.contentUTF8(), e);
        }
    }
}
