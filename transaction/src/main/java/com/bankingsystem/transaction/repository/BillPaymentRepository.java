package com.bankingsystem.transaction.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankingsystem.transaction.entity.BillPayment;

public interface BillPaymentRepository extends JpaRepository<BillPayment, Long> {
    List<BillPayment> findByCustomerIdOrderByPaidAtDesc(Long customerId);
    Optional<BillPayment> findByIdempotencyKey(String idempotencyKey);
}
