package com.bankingsystem.transaction.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

/**
 * The transfer code step did not pass. Each way it can fail has its own code, so a screen can
 * say which step failed instead of showing one vague sentence for all of them.
 */
public class TransferCodeRejectedException extends ApiFailure {

    public static final String REQUIRED = "TRANSFER_CONFIRMATION_REQUIRED";
    public static final String INVALID = "TRANSFER_CODE_INVALID";
    public static final String EXPIRED = "TRANSFER_CODE_EXPIRED";
    public static final String USED = "TRANSFER_CODE_USED";
    public static final String LOCKED = "TRANSFER_CODE_LOCKED";
    public static final String MISMATCH = "TRANSFER_CONFIRMATION_MISMATCH";
    public static final String SCHEDULED_NOT_ALLOWED = "SCHEDULED_TRANSFER_NEEDS_CONFIRMATION";

    public TransferCodeRejectedException(String code, String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, code, message);
    }
}
