package com.bankingsystem.transaction.helper;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.bankingsystem.transaction.dto.AccountStatementResponse;
import com.bankingsystem.transaction.dto.StatementLine;
import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionDirection;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.entity.TransactionType;

class AccountStatementBuilderTest {

    private static final LocalDateTime DAY_ONE = LocalDateTime.of(2026, 1, 10, 9, 0);
    private static final LocalDateTime START = LocalDateTime.of(1970, 1, 1, 0, 0);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 27, 23, 0);

    @Test
    void aReceivedTransferIsMoneyIn() {
        List<Transaction> ledger = List.of(
                row(1L, DAY_ONE, "100.00", TransactionType.TRANSFER, TransactionDirection.IN,
                        TransactionStatus.COMPLETED));

        AccountStatementResponse statement = AccountStatementBuilder.build(7L, "****1234", new BigDecimal("100.00"),
                START, NOW, 500, ledger);

        assertThat(statement.getOpeningBalance()).isEqualByComparingTo("0.00");
        assertThat(statement.getClosingBalance()).isEqualByComparingTo("100.00");
        assertThat(statement.getRows()).hasSize(1);
        StatementLine line = statement.getRows().get(0);
        assertThat(line.getSignedAmount()).isEqualByComparingTo("100.00");
        assertThat(line.getBalance()).isEqualByComparingTo("100.00");
        assertThat(line.getDirection()).isEqualTo("IN");
        assertThat(statement.isTruncated()).isFalse();
    }

    @Test
    void moneyOutCarriesANegativeSign() {
        List<Transaction> ledger = List.of(
                row(1L, DAY_ONE, "500.00", TransactionType.DEPOSIT, TransactionDirection.IN, TransactionStatus.COMPLETED),
                row(2L, DAY_ONE.plusHours(1), "100.00", TransactionType.TRANSFER, TransactionDirection.OUT,
                        TransactionStatus.COMPLETED));

        AccountStatementResponse statement = AccountStatementBuilder.build(7L, "****1234", new BigDecimal("400.00"),
                START, NOW, 500, ledger);

        assertThat(statement.getOpeningBalance()).isEqualByComparingTo("0.00");
        assertThat(statement.getClosingBalance()).isEqualByComparingTo("400.00");
        assertThat(statement.getRows().get(1).getSignedAmount()).isEqualByComparingTo("-100.00");
        assertThat(statement.getRows().get(1).getBalance()).isEqualByComparingTo("400.00");
    }

    @Test
    void aPeriodThatStartsMidLedgerOpensAtTheBalanceOfThatDay() {
        List<Transaction> ledger = List.of(
                row(1L, DAY_ONE, "500.00", TransactionType.DEPOSIT, TransactionDirection.IN, TransactionStatus.COMPLETED),
                row(2L, DAY_ONE.plusDays(1), "200.00", TransactionType.WITHDRAWAL, TransactionDirection.OUT,
                        TransactionStatus.COMPLETED),
                row(3L, DAY_ONE.plusDays(5), "50.00", TransactionType.TRANSFER, TransactionDirection.IN,
                        TransactionStatus.COMPLETED));

        AccountStatementResponse statement = AccountStatementBuilder.build(7L, "****1234", new BigDecimal("350.00"),
                DAY_ONE.plusDays(3), NOW, 500, ledger);

        assertThat(statement.getOpeningBalance()).isEqualByComparingTo("300.00");
        assertThat(statement.getClosingBalance()).isEqualByComparingTo("350.00");
        assertThat(statement.getRows()).hasSize(1);
        assertThat(statement.getRows().get(0).getBalance()).isEqualByComparingTo("350.00");
    }

    @Test
    void aCappedListStillReconciles() {
        List<Transaction> ledger = new ArrayList<>();
        for (int i = 1; i <= 250; i++) {
            ledger.add(row((long) i, DAY_ONE.plusMinutes(i), "10.00", TransactionType.DEPOSIT,
                    TransactionDirection.IN, TransactionStatus.COMPLETED));
        }

        AccountStatementResponse statement = AccountStatementBuilder.build(7L, "****1234", new BigDecimal("2500.00"),
                START, NOW, 100, ledger);

        assertThat(statement.getTotalRows()).isEqualTo(250);
        assertThat(statement.getReturnedRows()).isEqualTo(100);
        assertThat(statement.isTruncated()).isTrue();
        assertThat(statement.getOpeningBalance()).isEqualByComparingTo("0.00");
        assertThat(statement.getClosingBalance()).isEqualByComparingTo("2500.00");
        assertThat(statement.getRows().get(99).getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void aRejectedRowIsListedButDoesNotMoveTheBalance() {
        List<Transaction> ledger = List.of(
                row(1L, DAY_ONE, "500.00", TransactionType.DEPOSIT, TransactionDirection.IN, TransactionStatus.COMPLETED),
                row(2L, DAY_ONE.plusHours(1), "200.00", TransactionType.TRANSFER, TransactionDirection.OUT,
                        TransactionStatus.REJECTED));

        AccountStatementResponse statement = AccountStatementBuilder.build(7L, "****1234", new BigDecimal("500.00"),
                START, NOW, 500, ledger);

        assertThat(statement.getRows()).hasSize(2);
        assertThat(statement.getRows().get(1).getStatus()).isEqualTo("REJECTED");
        assertThat(statement.getRows().get(1).getBalance()).isEqualByComparingTo("500.00");
        assertThat(statement.getClosingBalance()).isEqualByComparingTo("500.00");
    }

    @Test
    void aLegacyDepositWithoutADirectionCountsAsMoneyIn() {
        List<Transaction> ledger = List.of(
                row(1L, DAY_ONE, "80.00", TransactionType.DEPOSIT, null, TransactionStatus.COMPLETED));

        AccountStatementResponse statement = AccountStatementBuilder.build(7L, "****1234", new BigDecimal("80.00"),
                START, NOW, 500, ledger);

        assertThat(statement.getRows().get(0).getSignedAmount()).isEqualByComparingTo("80.00");
        assertThat(statement.getClosingBalance()).isEqualByComparingTo("80.00");
    }

    @Test
    void anEmptyPeriodHoldsTheBalanceItStartedWith() {
        AccountStatementResponse statement = AccountStatementBuilder.build(7L, "****1234", new BigDecimal("120.00"),
                START, NOW, 500, List.of());

        assertThat(statement.getRows()).isEmpty();
        assertThat(statement.getOpeningBalance()).isEqualByComparingTo("120.00");
        assertThat(statement.getClosingBalance()).isEqualByComparingTo("120.00");
    }

    private static Transaction row(Long id, LocalDateTime when, String amount, TransactionType type,
            TransactionDirection direction, TransactionStatus status) {
        return Transaction.builder()
                .id(id)
                .accountId(7L)
                .transactionDate(when)
                .amount(new BigDecimal(amount))
                .type(type)
                .direction(direction)
                .status(status)
                .referenceNumber("REF" + id)
                .description("row " + id)
                .build();
    }
}
