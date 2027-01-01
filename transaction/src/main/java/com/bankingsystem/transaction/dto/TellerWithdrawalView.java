package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TellerWithdrawalView {

    private String transactionId;
    private Long accountId;
    private String accountNumber;
    private Long customerId;
    private BigDecimal amount;
    private String reference;
    private String narration;
    private String operator;
    private String status;
    private LocalDateTime postedAt;
    private String entryNumber;
    private BigDecimal balanceAfter;
    private String message;
}
