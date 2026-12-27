package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class CardAlreadyExistsException extends ApiFailure {

    public CardAlreadyExistsException(String message) {
        super(HttpStatus.CONFLICT, "CARD_ALREADY_EXISTS", message);
    }
}