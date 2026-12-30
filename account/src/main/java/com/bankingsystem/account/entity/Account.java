package com.bankingsystem.account.entity;

import java.math.BigDecimal;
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


@Entity
@Table(name = "accounts")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long customerId;

    @Column(unique = true, nullable = false)
    private String accountNumber;

    @Column(unique = true, length = 34)
    private String iban;

    @Column(name = "legacy_account_number")
    private String legacyAccountNumber;

    private BigDecimal balance;

    @Enumerated(EnumType.STRING)
    private AccountType accountType;

    private boolean active;

    @Column(name = "deactivated_by")
    private String deactivatedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "opening_status", nullable = false)
    @Builder.Default
    private AccountOpeningStatus openingStatus = AccountOpeningStatus.OPEN;

    @Column(name = "decision_reason")
    private String decisionReason;

    @Column(name = "application_id")
    private Long applicationId;

    @Column(name = "decided_by")
    private String decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;
}
