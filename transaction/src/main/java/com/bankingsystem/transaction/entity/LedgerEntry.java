package com.bankingsystem.transaction.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "ledger_entries")
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Size(max = 40)
    @Column(name = "entry_number", nullable = false, length = 40, unique = true)
    private String entryNumber;

    @NotNull
    @Column(name = "entry_date", nullable = false)
    private LocalDateTime entryDate;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private LedgerEntryKind kind;

    @Column(name = "transaction_id")
    private Long transactionId;

    @Size(max = 100)
    @Column(name = "operator_username", length = 100)
    private String operatorUsername;

    @Size(max = 250)
    @Column(length = 250)
    private String reason;
}
