package com.bankingsystem.card.entity;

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

@Entity
@Table(name = "cards")
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Data
public class Card {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "card_number", nullable = false, unique = true, length = 16)
    private String cardNumber;

    @Column(nullable = false)
    private String cardHolderName;

    private LocalDate expiryDate;

    @Column(name = "per_transaction_limit")
    private BigDecimal perTransactionLimit;

    @Column(name = "period_limit")
    private BigDecimal periodLimit;

    @Column(name = "period_type", nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private LimitPeriod periodType;

    @Column(name = "international_enabled", nullable = false)
    private boolean internationalEnabled;

    @Column(name = "pin_hash")
    private String pinHash;

    @Column(name = "pin_attempts", nullable = false)
    private int pinAttempts;

    @Column(name = "pin_locked_until")
    private LocalDateTime pinLockedUntil;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private CardNetwork cardNetwork;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private CardType cardType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CardStatus status;

    @Column(name = "account_id", nullable = false)
    private Long accountId;
}
