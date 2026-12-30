package com.bankingsystem.account.dto;

import java.math.BigDecimal;

import com.bankingsystem.account.entity.AccountType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AccountDto {

    private Long id;

    private Long customerId;

    private String accountNumber;

    private String iban;

    private BigDecimal balance;

    private AccountType accountType;

    private boolean active;
    private String deactivatedBy;

    private String openingStatus;

    private String decisionReason;
}