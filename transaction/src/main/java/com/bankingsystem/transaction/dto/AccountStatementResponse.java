package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A statement with the figures an accountant checks it against: the balance the period opened
 * with, the balance it closed with, and every row's balance after it. The opening balance comes
 * from the account's own ledger, so it stays right when the rows returned are capped.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountStatementResponse {

    private Long accountId;

    private String accountNumber;

    private LocalDateTime from;

    private LocalDateTime to;

    private BigDecimal openingBalance;

    private BigDecimal closingBalance;

    /** What the account holds now, which is not the period's balance when the period is in the past. */
    private BigDecimal currentBalance;

    private long totalRows;

    private int returnedRows;

    private boolean truncated;

    private int rowLimit;

    private List<StatementLine> rows;
}
