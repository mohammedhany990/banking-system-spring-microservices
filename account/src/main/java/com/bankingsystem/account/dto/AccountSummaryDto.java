package com.bankingsystem.account.dto;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** The figures the admin overview shows for the whole bank. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AccountSummaryDto {

    private int totalAccounts;
    private BigDecimal totalBalance;
    private long pendingOpenings;
}
