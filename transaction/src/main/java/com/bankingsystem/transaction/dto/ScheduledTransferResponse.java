package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.bankingsystem.transaction.entity.ScheduledTransfer;
import com.bankingsystem.transaction.helper.AccountMask;

/**
 * A transfer the customer dated, as the customer's own screens see it. The destination is masked
 * and the customer id is left out: a list of a customer's own transfers has no reason to carry
 * either, and the entity must not travel out of the service as it is.
 */
public record ScheduledTransferResponse(
        Long id,
        Long fromAccountId,
        String toAccountNumber,
        BigDecimal amount,
        String description,
        LocalDate executeOn,
        String status,
        String failureReason,
        String referenceNumber,
        LocalDateTime createdAt,
        LocalDateTime executedAt) {

    public static ScheduledTransferResponse of(ScheduledTransfer transfer) {
        return new ScheduledTransferResponse(
                transfer.getId(),
                transfer.getFromAccountId(),
                mask(transfer.getToAccountNumber()),
                transfer.getAmount(),
                transfer.getDescription(),
                transfer.getExecuteOn(),
                transfer.getStatus().name(),
                transfer.getFailureReason(),
                transfer.getReferenceNumber(),
                transfer.getCreatedAt(),
                transfer.getExecutedAt());
    }

    private static String mask(String accountNumber) {
        return accountNumber == null ? null
                : AccountMask.of(accountNumber);
    }
}
