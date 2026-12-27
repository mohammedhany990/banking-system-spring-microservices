package com.bankingsystem.loan.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateLoanRequest {
    private Long customerId;
    private Long accountId;
    private BigDecimal amount;
    private Integer termInMonths;
    private Double interestRate;
}