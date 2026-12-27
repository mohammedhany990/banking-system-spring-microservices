package com.bankingsystem.transaction.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.TransactionResponse;
import com.bankingsystem.transaction.entity.ScheduledTransfer;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.helper.BankClock;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.ScheduledTransferRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Transfers a customer dates for later. The destination is resolved when the transfer is
 * scheduled, so a wrong number is refused while the customer is looking at it, not on the day
 * the money was meant to leave. The scheduler sends whatever is due; the ceiling the customer
 * set still applies, because the send goes through the same path as a transfer made now.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ScheduledTransferService {

    private final ScheduledTransferRepository scheduledTransferRepository;
    private final TransactionService transactionService;
    private final BankClock bankClock;
    private final FailedScheduledTransferNotifier failedScheduledTransferNotifier;

    @Transactional
    public ScheduledTransfer create(Long fromAccountId, String toAccountNumber, BigDecimal amount,
            String description, LocalDate executeOn) {
        Long customerId = CallerIdentity.requireCustomerId();
        if (fromAccountId == null || toAccountNumber == null || toAccountNumber.isBlank()
                || amount == null || amount.compareTo(BigDecimal.ZERO) <= 0 || executeOn == null) {
            throw new InvalidTransactionException(
                    "A source account, a destination account number, a positive amount and a date are required");
        }
        if (executeOn.isBefore(bankClock.today())) {
            throw new InvalidTransactionException("A scheduled transfer cannot be dated in the past");
        }
        AccountDto from = transactionService.getAccountForInternal(fromAccountId);
        CallerIdentity.requireOwnership(from.getCustomerId());
        AccountDto to = transactionService.resolveAccountForInternal(toAccountNumber.trim());
        if (to.getId().equals(from.getId())) {
            throw new InvalidTransactionException("Cannot transfer to the same account");
        }
        return scheduledTransferRepository.save(ScheduledTransfer.builder()
                .customerId(customerId)
                .fromAccountId(from.getId())
                .toAccountId(to.getId())
                .toAccountNumber(to.getAccountNumber())
                .amount(amount)
                .description(description)
                .executeOn(executeOn)
                .status(ScheduledTransfer.Status.SCHEDULED)
                .createdAt(LocalDateTime.now())
                .build());
    }

    public List<ScheduledTransfer> list() {
        return scheduledTransferRepository.findByCustomerIdOrderByExecuteOnDesc(
                CallerIdentity.requireCustomerId());
    }

    @Transactional
    public void cancel(Long id) {
        ScheduledTransfer scheduled = scheduledTransferRepository.findById(id)
                .orElseThrow(() -> new InvalidTransactionException("Scheduled transfer not found"));
        CallerIdentity.requireOwnership(scheduled.getCustomerId());
        if (scheduled.getStatus() != ScheduledTransfer.Status.SCHEDULED) {
            throw new InvalidTransactionException("Only a transfer that has not gone out yet can be cancelled");
        }
        scheduled.setStatus(ScheduledTransfer.Status.CANCELLED);
        scheduledTransferRepository.save(scheduled);
    }

    /**
     * Sends every transfer dated today or earlier that has not gone out. One failing does not
     * stop the others: it is marked failed with the code that says why, and the customer is told
     * what happened and why. A transfer dated for later is never retried on its own, so staying
     * silent would leave the customer believing a payment went out when it did not.
     */
    @Transactional
    public int executeDue() {
        List<ScheduledTransfer> due = scheduledTransferRepository
                .findByStatusAndExecuteOnLessThanEqual(ScheduledTransfer.Status.SCHEDULED, bankClock.today());
        int executed = 0;
        for (ScheduledTransfer scheduled : due) {
            try {
                TransactionResponse response = transactionService.executeScheduledTransfer(scheduled);
                scheduled.setStatus(ScheduledTransfer.Status.EXECUTED);
                scheduled.setReferenceNumber(response.getReferenceNumber());
                executed++;
            } catch (Exception failure) {
                String reason = failedScheduledTransferNotifier.reasonCode(failure);
                log.warn("Scheduled transfer {} did not go out: {}", scheduled.getId(), failure.getMessage());
                scheduled.setStatus(ScheduledTransfer.Status.FAILED);
                scheduled.setFailureReason(reason);
                failedScheduledTransferNotifier.scheduledTransferFailed(scheduled.getCustomerId(),
                        scheduled.getAmount(),
                        FailedScheduledTransferNotifier.masked(scheduled.getToAccountNumber()),
                        scheduled.getExecuteOn(), reason);
            }
            scheduled.setExecutedAt(LocalDateTime.now());
            scheduledTransferRepository.save(scheduled);
        }
        return executed;
    }
}
