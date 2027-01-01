package com.bankingsystem.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LoanView(Long id, Long customerId, Long accountId, BigDecimal amount, Integer termInMonths,
        Double interestRate, String status, String rejectionReason, LocalDate createdAt, LocalDate dueDate) {
}
