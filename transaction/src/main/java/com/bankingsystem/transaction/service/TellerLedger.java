package com.bankingsystem.transaction.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.transaction.entity.LedgerEntry;
import com.bankingsystem.transaction.entity.LedgerEntryKind;
import com.bankingsystem.transaction.entity.LedgerLeg;
import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.repository.TransactionRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TellerLedger {

    private final TransactionRepository transactionRepository;
    private final LedgerService ledgerService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Transaction reserve(Transaction row) {
        row.setStatus(TransactionStatus.PENDING);
        return transactionRepository.saveAndFlush(row);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void refuse(Long transactionId) {
        transactionRepository.findById(transactionId).ifPresent(row -> {
            row.setStatus(TransactionStatus.REJECTED);
            row.setIdempotencyKey(null);
            transactionRepository.save(row);
        });
    }

    @Transactional
    public LedgerEntry complete(Long transactionId, LedgerEntryKind kind, String operator, String reason,
            LedgerLeg debit, LedgerLeg credit, Long reversesTransactionId) {
        Transaction row = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new InvalidTransactionException("The posting " + transactionId + " is gone"));
        LedgerEntry entry = ledgerService.post(kind, transactionId, operator, reason, debit, credit);
        row.setStatus(TransactionStatus.COMPLETED);
        row.setLedgerEntryId(entry.getId());
        transactionRepository.save(row);
        if (reversesTransactionId != null) {
            Transaction reversed = transactionRepository.findById(reversesTransactionId)
                    .orElseThrow(() -> new InvalidTransactionException(
                            "The deposit " + reversesTransactionId + " is gone"));
            reversed.setStatus(TransactionStatus.REVERSED);
            transactionRepository.save(reversed);
        }
        return entry;
    }
}
