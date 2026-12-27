package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class CardNotFoundException extends ApiFailure {

    public CardNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "CARD_NOT_FOUND", message);
    }
}