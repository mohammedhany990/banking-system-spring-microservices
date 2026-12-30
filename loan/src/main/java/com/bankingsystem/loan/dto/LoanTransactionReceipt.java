package com.bankingsystem.loan.dto;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoanTransactionReceipt {
    private String transactionId;
    private String referenceNumber;
    private BigDecimal balanceAfterTransaction;

    private String transactionStatus;
}
