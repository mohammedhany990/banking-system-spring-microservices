package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class TransferFailedException extends ApiFailure {
    public TransferFailedException() {
        super(HttpStatus.BAD_GATEWAY, "TRANSFER_FAILED", "TransferFailed");
    }
    public TransferFailedException(String message) {
        super(HttpStatus.BAD_GATEWAY, "TRANSFER_FAILED", message);
    }
}