package com.bankingsystem.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import com.bankingsystem.transaction.entity.BillPayment;
import com.bankingsystem.transaction.repository.BillPaymentRepository;

@DataJpaTest
class BillPaymentRepositoryTest {

    @Autowired
    private BillPaymentRepository payments;

    private BillPayment payment(long customerId, String key, String status) {
        return BillPayment.builder()
                .customerId(customerId)
                .accountId(customerId * 10)
                .billerCode("ELEC")
                .billerName("Electricity Company")
                .billReference("INV-1001")
                .amount(new BigDecimal("75.00"))
                .status(status)
                .paidAt("COMPLETED".equals(status) ? LocalDateTime.now() : null)
                .idempotencyKey(key)
                .build();
    }

    @Test
    void theSameRequestKeyIsTwoPaymentsForTwoCustomers() {
        BillPayment first = payments.saveAndFlush(payment(1L, "retry-1", "COMPLETED"));
        BillPayment second = payments.saveAndFlush(payment(2L, "retry-1", "COMPLETED"));

        assertEquals(first.getId(), payments.findByCustomerIdAndIdempotencyKey(1L, "retry-1").orElseThrow().getId());
        assertEquals(second.getId(), payments.findByCustomerIdAndIdempotencyKey(2L, "retry-1").orElseThrow().getId());
        assertTrue(payments.findByCustomerIdAndIdempotencyKey(3L, "retry-1").isEmpty());
    }

    @Test
    void oneCustomerCannotUseTheSameRequestKeyTwice() {
        payments.saveAndFlush(payment(1L, "retry-1", "COMPLETED"));

        assertThrows(DataIntegrityViolationException.class,
                () -> payments.saveAndFlush(payment(1L, "retry-1", "COMPLETED")));
    }

    @Test
    void theHistoryListsOnlyPaymentsThatWentThrough() {
        payments.saveAndFlush(payment(1L, "done", "COMPLETED"));
        payments.saveAndFlush(payment(1L, "waiting", "PENDING"));
        payments.saveAndFlush(payment(1L, "refused", "FAILED"));
        payments.saveAndFlush(payment(2L, "someone-else", "COMPLETED"));

        List<BillPayment> history = payments.findByCustomerIdAndStatusOrderByPaidAtDesc(1L, "COMPLETED");

        assertEquals(1, history.size());
        assertEquals("done", history.get(0).getIdempotencyKey());
    }
}
