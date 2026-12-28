package com.bankingsystem.transaction.statement;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.bankingsystem.transaction.dto.StatementLine;

/**
 * Everything one printed statement says. The account number is the masked one the screen shows,
 * and the balances are the ones the statement page was given, so the paper and the screen agree.
 */
public record StatementPdfData(
        String customerName,
        String accountNumber,
        LocalDateTime from,
        LocalDateTime to,
        BigDecimal openingBalance,
        BigDecimal closingBalance,
        long totalRows,
        List<StatementLine> rows,
        LocalDateTime generatedAt,
        StatementLanguage language) {
}
