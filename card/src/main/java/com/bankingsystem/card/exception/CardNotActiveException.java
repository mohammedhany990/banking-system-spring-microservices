package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class CardNotActiveException extends ApiFailure {
    public CardNotActiveException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "CARD_NOT_ACTIVE", message);
    }
}