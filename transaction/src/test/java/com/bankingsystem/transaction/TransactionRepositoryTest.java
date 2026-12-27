package com.bankingsystem.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionDirection;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.entity.TransactionType;
import com.bankingsystem.transaction.repository.TransactionRepository;

@DataJpaTest
class TransactionRepositoryTest {

    @Autowired
    private TransactionRepository transactions;

    private Transaction row(long customerId, String key) {
        return Transaction.builder()
                .accountId(customerId * 10)
                .customerId(customerId)
                .amount(new BigDecimal("40.00"))
                .type(TransactionType.DEPOSIT)
                .direction(TransactionDirection.IN)
                .status(TransactionStatus.COMPLETED)
                .transactionDate(LocalDateTime.now())
                .referenceNumber("TXN-TEST")
                .idempotencyKey(key)
                .build();
    }

    @Test
    void theSameRequestKeyIsTwoTransactionsForTwoCustomers() {
        Transaction first = transactions.saveAndFlush(row(1L, "retry-1"));
        Transaction second = transactions.saveAndFlush(row(2L, "retry-1"));

        assertEquals(first.getId(), transactions.findByCustomerIdAndIdempotencyKey(1L, "retry-1").orElseThrow().getId());
        assertEquals(second.getId(),
                transactions.findByCustomerIdAndIdempotencyKey(2L, "retry-1").orElseThrow().getId());
        assertTrue(transactions.findByCustomerIdAndIdempotencyKey(3L, "retry-1").isEmpty());
    }

    @Test
    void oneCustomerCannotUseTheSameRequestKeyTwice() {
        transactions.saveAndFlush(row(1L, "retry-1"));

        assertThrows(DataIntegrityViolationException.class, () -> transactions.saveAndFlush(row(1L, "retry-1")));
    }
}
