package com.bankingsystem.transaction.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "bill_payments", uniqueConstraints = @UniqueConstraint(
        name = "uk_bill_payments_customer_idempotency", columnNames = { "customer_id", "idempotency_key" }))
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class BillPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long customerId;

    @Column(nullable = false)
    private Long accountId;

    @Column(nullable = false)
    private String billerCode;

    @Column(nullable = false)
    private String billerName;

    @Column(nullable = false)
    private String billReference;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private String status;

    /** When the money left. Empty until the payment completes. */
    private LocalDateTime paidAt;

    /** The caller's request key, unique inside one customer's payments. */
    @Column(name = "idempotency_key")
    private String idempotencyKey;
}
