package com.bankingsystem.transaction.helper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.bankingsystem.transaction.dto.AccountStatementResponse;
import com.bankingsystem.transaction.dto.StatementLine;
import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionDirection;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.entity.TransactionType;

/**
 * Turns an account's whole ledger into a statement that reconciles.
 *
 * The account balance is the sum of every completed row on the ledger, so the balance before the
 * oldest row is the current balance minus that sum. Walking the ledger forward from there gives
 * the true balance before each row, which is the period's opening balance when the row is the
 * first one inside the period. Nothing here depends on which rows are returned, so a capped list
 * still carries the right opening and closing figures.
 */
public final class AccountStatementBuilder {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private AccountStatementBuilder() {
    }

    public static AccountStatementResponse build(Long accountId, String accountNumber, BigDecimal currentBalance,
            LocalDateTime from, LocalDateTime to, int rowLimit, List<Transaction> ledger) {

        List<Transaction> ordered = new ArrayList<>();
        if (ledger != null) {
            ordered.addAll(ledger);
        }
        ordered.sort(Comparator
                .comparing(Transaction::getTransactionDate, Comparator.nullsLast(Comparator.<LocalDateTime>naturalOrder()))
                .thenComparing(Transaction::getId, Comparator.nullsLast(Comparator.<Long>naturalOrder())));

        BigDecimal moved = ZERO;
        for (Transaction transaction : ordered) {
            if (movesMoney(transaction)) {
                moved = moved.add(signedAmount(transaction));
            }
        }
        BigDecimal balance = money(currentBalance).subtract(moved);

        BigDecimal opening = null;
        BigDecimal periodNet = ZERO;
        List<StatementLine> periodRows = new ArrayList<>();
        for (Transaction transaction : ordered) {
            boolean inside = !transaction.getTransactionDate().isBefore(from)
                    && !transaction.getTransactionDate().isAfter(to);
            if (inside && opening == null) {
                opening = balance;
            }
            if (movesMoney(transaction)) {
                BigDecimal signed = signedAmount(transaction);
                balance = balance.add(signed);
                if (inside) {
                    periodNet = periodNet.add(signed);
                }
            }
            if (inside) {
                periodRows.add(line(transaction, balance));
            }
        }
        if (opening == null) {
            opening = balance;
        }
        BigDecimal closing = opening.add(periodNet);

        int total = periodRows.size();
        int limit = Math.max(rowLimit, 1);
        List<StatementLine> shown = total > limit ? new ArrayList<>(periodRows.subList(0, limit)) : periodRows;

        return AccountStatementResponse.builder()
                .accountId(accountId)
                .accountNumber(accountNumber)
                .from(from)
                .to(to)
                .openingBalance(money(opening))
                .closingBalance(money(closing))
                .currentBalance(money(currentBalance))
                .totalRows(total)
                .returnedRows(shown.size())
                .truncated(total > shown.size())
                .rowLimit(limit)
                .rows(shown)
                .build();
    }

    /**
     * The amount with its direction attached. The direction is what decides the sign: a received
     * transfer is money in even though its type is TRANSFER, and a deposit is money in even if a
     * legacy row never recorded a direction.
     */
    public static BigDecimal signedAmount(Transaction transaction) {
        BigDecimal amount = money(transaction.getAmount());
        return direction(transaction) == TransactionDirection.IN ? amount : amount.negate();
    }

    public static TransactionDirection direction(Transaction transaction) {
        if (transaction.getDirection() != null) {
            return transaction.getDirection();
        }
        return transaction.getType() == TransactionType.DEPOSIT ? TransactionDirection.IN : TransactionDirection.OUT;
    }

    /**
     * Whether this row moved money.
     *
     * A completed row did. A reversed one did too: the money left (or arrived) when it was posted,
     * and the reversal is a second row of its own that moves it back. Leaving the reversed row out
     * counted the reversal without the deposit it reverses, so the period's opening balance came
     * out a whole deposit too high and the running balance walked off by the same amount. A pending
     * or rejected row never moved anything and still counts for nothing.
     */
    private static boolean movesMoney(Transaction transaction) {
        return transaction.getStatus() == TransactionStatus.COMPLETED
                || transaction.getStatus() == TransactionStatus.REVERSED;
    }

    private static StatementLine line(Transaction transaction, BigDecimal balance) {
        return StatementLine.builder()
                .date(transaction.getTransactionDate())
                .reference(transaction.getReferenceNumber())
                .type(transaction.getType() == null ? null : transaction.getType().name())
                .status(transaction.getStatus() == null ? null : transaction.getStatus().name())
                .direction(direction(transaction).name())
                .description(transaction.getDescription())
                .descriptionCode(transaction.getDescriptionCode())
                .descriptionParam(transaction.getDescriptionParam())
                .descriptionParam2(transaction.getDescriptionParam2())
                .source(transaction.getDepositSource() == null ? null : transaction.getDepositSource().name())
                .sourceReference(transaction.getSourceReference())
                .operator(transaction.getOperatorUsername())
                .relatedAccountId(transaction.getRelatedAccountId())
                .amount(money(transaction.getAmount()))
                .signedAmount(money(signedAmount(transaction)))
                .balance(money(balance))
                .build();
    }

    private static BigDecimal money(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }
}
