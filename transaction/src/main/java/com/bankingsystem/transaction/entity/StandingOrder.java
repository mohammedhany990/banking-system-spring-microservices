package com.bankingsystem.transaction.entity;

import java.math.BigDecimal;
import java.time.Instant;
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
@Table(name = "standing_orders")
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class StandingOrder {

    public enum Frequency {
        WEEKLY,
        MONTHLY
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long customerId;

    @Column(nullable = false)
    private Long fromAccountId;

    @Column(nullable = false)
    private Long toAccountId;

    private String toAccountNumber;

    private String toAccountName;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Frequency frequency;

    @Column(nullable = false)
    private LocalDate nextExecutionDate;

    private Integer scheduledDay;

    private LocalDate lastExecutedDate;

    @Column(nullable = false)
    private boolean active;

    private int failureCount;

    private String lastFailureReason;

    private Instant lastFailureAt;

    private Instant claimedAt;

    private String claimedBy;
}
