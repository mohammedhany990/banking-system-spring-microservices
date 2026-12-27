package com.bankingsystem.account.helper;

import java.math.BigDecimal;

import org.springframework.stereotype.Component;

import com.bankingsystem.account.dto.AccountDto;
import com.bankingsystem.account.dto.CreateAccountRequest;
import com.bankingsystem.account.entity.Account;

@Component
public class AccountMapper {

    public AccountDto toDto(Account bankAccount) {
        if (bankAccount == null) {
            return null;
        }
        return AccountDto.builder()
                .id(bankAccount.getId())
                .customerId(bankAccount.getCustomerId())
                .accountNumber(bankAccount.getAccountNumber())
                .iban(bankAccount.getIban())
                .balance(bankAccount.getBalance() != null ? bankAccount.getBalance() : BigDecimal.ZERO)
                .accountType(bankAccount.getAccountType())
                .active(bankAccount.isActive())
                .openingStatus(bankAccount.getOpeningStatus() == null ? null : bankAccount.getOpeningStatus().name())
                .decisionReason(bankAccount.getDecisionReason())
                .build();
    }

    public Account toEntity(AccountDto bankAccountDto) {
    
        return Account.builder()
                .id(bankAccountDto.getId())
                .customerId(bankAccountDto.getCustomerId())
                .accountNumber(bankAccountDto.getAccountNumber())
                .iban(bankAccountDto.getIban())
                .balance(bankAccountDto.getBalance() != null ? bankAccountDto.getBalance() : BigDecimal.ZERO)   
                .accountType(bankAccountDto.getAccountType())
                .active(bankAccountDto.isActive())
                .build();
    }
    public Account toEntity(CreateAccountRequest createAccountDto) {
        if (createAccountDto == null) {
            return null;
        }
        return Account.builder()
                .customerId(createAccountDto.getCustomerId())
                .balance(createAccountDto.getBalance() != null ? createAccountDto.getBalance() : BigDecimal.ZERO)
                .accountType(createAccountDto.getAccountType())
                .active(true)
                .build();
    }
    
}