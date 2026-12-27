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
public class LoanMoneyRequest {
    private Long accountId;
    private Long loanId;
    private Integer installment;
    private BigDecimal amount;
    private String description;
}
