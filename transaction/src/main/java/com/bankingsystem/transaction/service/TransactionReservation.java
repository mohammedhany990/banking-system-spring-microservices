package com.bankingsystem.transaction.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.repository.TransactionRepository;

import lombok.RequiredArgsConstructor;

/**
 * The row that makes a retried request safe, written and committed before any money moves.
 *
 * A row saved inside the caller's transaction is not visible to another request until that
 * transaction ends, which is after the money has already moved: two copies of one request would
 * both find no row, both debit, and only one would be able to write its record. This writes the
 * row in a transaction of its own, so the key is claimed before the debit is asked for and the
 * second copy is refused by the database rather than by a check that ran too early.
 */
@Service
@RequiredArgsConstructor
public class TransactionReservation {

    private final TransactionRepository transactionRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Transaction reserve(Transaction row) {
        row.setStatus(TransactionStatus.PENDING);
        return transactionRepository.saveAndFlush(row);
    }
}
