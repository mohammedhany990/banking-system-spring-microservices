package com.bankingsystem.transaction.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.TransactionResponse;
import com.bankingsystem.transaction.entity.ScheduledTransfer;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.exception.TransferCodeRejectedException;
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

    /** How long a claim may stand before the row is put back for a retry. */
    private static final Duration CLAIM_TIMEOUT = Duration.ofMinutes(30);

    private final ScheduledTransferRepository scheduledTransferRepository;

    /** Above this, a dated transfer is refused too: the date is not a way around the code. */
    @org.springframework.beans.factory.annotation.Value("${banking.transfers.confirmation-threshold:25000}")
    private java.math.BigDecimal confirmationCeiling;
    private final TransactionService transactionService;
    private final TransferConfirmationService transferConfirmationService;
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
        // A dated transfer goes out while nobody is watching, so there is nowhere to type a code.
        // Rather than let the date become a way around the code, a customer who asks for a code on
        // every transfer is told to send this one now.
        boolean asksForACode = transferConfirmationService.isRequired(customerId);
        boolean overTheCeiling = com.bankingsystem.transaction.helper.TransferCodeRule
                .requiresCode(false, amount, confirmationCeiling);
        if (asksForACode || overTheCeiling) {
            throw new TransferCodeRejectedException(TransferCodeRejectedException.SCHEDULED_NOT_ALLOWED,
                    "A dated transfer cannot carry the code this one needs; send it now");
        }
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
     * Sends every transfer dated today or earlier that has not gone out. Each row is claimed first,
     * so two senders never send the same one, and the send itself carries the row's own idempotency
     * key, so a retry after a crash answers from the row it already wrote instead of moving the
     * money twice. One failing does not stop the others: it is marked failed with the code that
     * says why, the customer is told what happened and why, and the rest still run. A transfer
     * dated for later is never retried on its own, so staying silent would leave the customer
     * believing a payment went out when it did not.
     *
     * The claim is proven by the conditional update and the idempotency key, not by the journey:
     * proving it end to end needs two senders picking the same row at the same moment, which the
     * single-instance journey cannot produce.
     */
    public int executeDue() {
        int released = scheduledTransferRepository
                .releaseStaleClaims(LocalDateTime.now().minus(CLAIM_TIMEOUT));
        if (released > 0) {
            log.warn("Put {} scheduled transfers back after a claim that never finished", released);
        }
        List<ScheduledTransfer> due = scheduledTransferRepository
                .findByStatusAndExecuteOnLessThanEqual(ScheduledTransfer.Status.SCHEDULED, bankClock.today());
        int executed = 0;
        for (ScheduledTransfer scheduled : due) {
            if (scheduledTransferRepository.claim(scheduled.getId(), LocalDateTime.now()) == 0) {
                log.info("Scheduled transfer {} was claimed by another sender", scheduled.getId());
                continue;
            }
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
