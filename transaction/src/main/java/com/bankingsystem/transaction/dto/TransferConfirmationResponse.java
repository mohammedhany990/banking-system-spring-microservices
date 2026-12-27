package com.bankingsystem.transaction.dto;

import java.time.LocalDateTime;

/** Which challenge to send the code back with, and when it stops being accepted. */
public record TransferConfirmationResponse(Long confirmationId, LocalDateTime expiresAt) {
}
