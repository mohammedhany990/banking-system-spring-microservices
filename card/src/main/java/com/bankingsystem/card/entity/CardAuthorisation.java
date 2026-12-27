package com.bankingsystem.card.entity;

import java.math.BigDecimal;
import java.time.Instant;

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

/**
 * One payment that asked this card for money, and what the card service answered. Approved rows
 * are also what the period limit is counted from, so the limit is enforced against real spend
 * rather than a counter that can drift.
 */
@Entity
@Table(name = "card_authorisations")
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Data
public class CardAuthorisation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "card_id", nullable = false)
    private Long cardId;

    @Column(nullable = false, length = 120)
    private String merchant;

    @Column(nullable = false)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "exchange_rate", nullable = false, precision = 18, scale = 6)
    private BigDecimal exchangeRate;

    @Column(name = "amount_in_egp", nullable = false)
    private BigDecimal amountInEgp;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private AuthorisationOutcome outcome;

    @Column(name = "decline_code", length = 64)
    private String declineCode;

    @Column(nullable = false, length = 40)
    private String reference;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
}
