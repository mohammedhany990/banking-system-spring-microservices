package com.bankingsystem.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LoanApplicationView(Long id, Long customerId, Long accountId, BigDecimal amount,
        Integer termInMonths, Double interestRate, String status, String rejectionReason, LocalDate createdAt,
        LocalDate dueDate, String customerName) {
}
