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
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "transactions", uniqueConstraints = @UniqueConstraint(
        name = "uk_transactions_customer_idempotency", columnNames = { "customer_id", "idempotency_key" }))
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    private Long accountId;

    /** The customer the account belongs to, so a request key is scoped to one customer's money. */
    private Long customerId;

    @NotNull
    private LocalDateTime transactionDate;

    @NotNull
    @Digits(integer = 16, fraction = 2)
    @Column(precision = 18, scale = 2)
    private BigDecimal amount;

    @NotNull
    @Enumerated(EnumType.STRING)
    private TransactionType type;

    @Size(max = 250)
    private String description;

    /**
     * The sentence behind the description, as a code and the values it is written around, so a
     * statement can print it in the reader's language. Empty on rows written before this existed,
     * which keep their composed sentence.
     */
    @Column(name = "description_code")
    private String descriptionCode;

    @Column(name = "description_param")
    private String descriptionParam;

    @Column(name = "description_param2")
    private String descriptionParam2;

    private Long relatedAccountId;

    /** The account on the other side of a transfer, recorded when the row is written. */
    private String counterpartyAccountNumber;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TransactionDirection direction;

    @NotNull
    @Enumerated(EnumType.STRING)
    private TransactionStatus status;

    @Size(max = 100)
    private String referenceNumber;

    @Column(name = "idempotency_key")
    private String idempotencyKey;

    /** Where the money came from, for a deposit: cash at a branch, a cheque or an incoming transfer. */
    @Enumerated(EnumType.STRING)
    @Column(name = "deposit_source", length = 24)
    private DepositSource depositSource;

    /** The operator's own reference for the money: a receipt, a cheque number, a transfer reference. */
    @Size(max = 100)
    @Column(name = "source_reference", length = 100)
    private String sourceReference;

    @Size(max = 100)
    @Column(name = "operator_username", length = 100)
    private String operatorUsername;

    @Column(name = "reversal_of_id")
    private Long reversalOfId;

    @Size(max = 250)
    @Column(name = "reversal_reason", length = 250)
    private String reversalReason;

    @Column(name = "ledger_entry_id")
    private Long ledgerEntryId;

}
