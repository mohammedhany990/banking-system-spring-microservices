package com.bankingsystem.transaction.service;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.transaction.entity.BillPayment;
import com.bankingsystem.transaction.repository.BillPaymentRepository;

import lombok.RequiredArgsConstructor;

/**
 * The record of a bill payment, written before the money is asked for and finished after. Every
 * step commits on its own, so the row survives whatever happens next: a payment that fails half
 * way still says what was attempted and under which request key.
 */
@Service
@RequiredArgsConstructor
public class BillPaymentLedger {

    public static final String PENDING = "PENDING";
    public static final String COMPLETED = "COMPLETED";
    public static final String FAILED = "FAILED";

    private final BillPaymentRepository billPaymentRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public BillPayment recordPending(BillPayment payment) {
        payment.setStatus(PENDING);
        payment.setPaidAt(null);
        return billPaymentRepository.saveAndFlush(payment);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public BillPayment recordCompleted(BillPayment payment) {
        payment.setStatus(COMPLETED);
        payment.setPaidAt(LocalDateTime.now());
        return billPaymentRepository.saveAndFlush(payment);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public BillPayment recordFailed(BillPayment payment) {
        payment.setStatus(FAILED);
        return billPaymentRepository.saveAndFlush(payment);
    }
}
