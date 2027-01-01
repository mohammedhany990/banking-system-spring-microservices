package com.bankingsystem.loan.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class LoanDto {
    private Long id;
    private Long customerId;
    private Long accountId;
    private BigDecimal amount;
    private Integer termInMonths;
    private Double interestRate;
    private String productCode;
    private String productName;
    private String status;
    private String rejectionReason;
    private LocalDate createdAt;
    private LocalDate dueDate;
    private LocalDate disbursedAt;
    private String disbursementReference;
    private BigDecimal monthlyPayment;
    private BigDecimal totalPayable;
    private BigDecimal totalInterest;
    private BigDecimal amountRepaid;
    private BigDecimal outstandingBalance;
    private Integer installmentsPaid;
    private Integer installmentsTotal;
    private LocalDate nextDueDate;
}
