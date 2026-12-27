package com.bankingsystem.transaction.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A customer's own ceiling on transfers: what they may send in one day and in one month.
 * A null ceiling means the customer has not set that one.
 */
@Entity
@Table(name = "transfer_limits")
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TransferLimit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long customerId;

    @Column(precision = 18, scale = 2)
    private BigDecimal dailyLimit;

    @Column(precision = 18, scale = 2)
    private BigDecimal monthlyLimit;

    /** Whether the customer asked to be sent a code before every transfer. */
    @Column(nullable = false)
    private boolean confirmTransfers;

    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
