package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class CardExpiredException extends ApiFailure {
    public CardExpiredException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "CARD_EXPIRED", message);
    }
}