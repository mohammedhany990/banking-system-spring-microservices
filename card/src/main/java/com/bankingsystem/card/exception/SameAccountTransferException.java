package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class SameAccountTransferException extends ApiFailure {
   
    public SameAccountTransferException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "TRANSFER_SAME_ACCOUNT", message);
    }
}
