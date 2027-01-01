package com.bankingsystem.loan.entity;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "loans")
public class Loan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long customerId;
    private Long accountId;

    private BigDecimal amount;
    private Integer termInMonths;
    private Double interestRate;

    private String productCode;
    private String productName;

    @Enumerated(EnumType.STRING)
    private LoanStatus status;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    private LocalDate createdAt;
    private LocalDate dueDate;

    private LocalDate disbursedAt;
    private BigDecimal disbursedAmount;
    private String disbursementReference;
}
