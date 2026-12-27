package com.bankingsystem.transaction.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class TransferException extends ApiFailure {

    public TransferException() {
        super(HttpStatus.BAD_GATEWAY, "TRANSFER_FAILED", "Transfer");
    }

    public TransferException(String message) {
        super(HttpStatus.BAD_GATEWAY, "TRANSFER_FAILED", message);
    }

    public TransferException(String message, Throwable cause) {
        super(HttpStatus.BAD_GATEWAY, "TRANSFER_FAILED", message, cause);
    }

    public TransferException(Throwable cause) {
        super(HttpStatus.BAD_GATEWAY, "TRANSFER_FAILED", "Transfer failed", cause);
    }
}
