package com.bankingsystem.transaction.entity;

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
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "ledger_postings")
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class LedgerPosting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Column(name = "entry_id", nullable = false)
    private Long entryId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LedgerSide side;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "account_kind", nullable = false, length = 20)
    private LedgerAccountKind accountKind;

    @Enumerated(EnumType.STRING)
    @Column(name = "treasury_account", length = 40)
    private TreasuryAccount treasuryAccount;

    @Column(name = "bank_account_id")
    private Long bankAccountId;

    @NotNull
    @Digits(integer = 16, fraction = 2)
    @Column(precision = 18, scale = 2, nullable = false)
    private BigDecimal amount;

    @NotNull
    @Column(name = "posted_at", nullable = false)
    private LocalDateTime postedAt;
}
