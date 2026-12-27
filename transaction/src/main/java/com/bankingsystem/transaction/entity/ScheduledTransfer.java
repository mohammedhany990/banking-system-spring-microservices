package com.bankingsystem.transaction.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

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

/** A transfer the customer dated for later, which the scheduler sends on that day. */
@Entity
@Table(name = "scheduled_transfers")
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ScheduledTransfer {

    public enum Status {
        SCHEDULED,
        /** Claimed by one sender; it is being sent right now. */
        EXECUTING,
        EXECUTED,
        CANCELLED,
        FAILED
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

    @Column(nullable = false)
    private String toAccountNumber;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    private String description;

    @Column(nullable = false)
    private LocalDate executeOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    /** A failure code, never the server's English sentence: a screen translates it. */
    private String failureReason;

    private String referenceNumber;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    /** When a sender claimed this row. A claim older than the recovery window is put back. */
    private LocalDateTime claimedAt;

    private LocalDateTime executedAt;
}
