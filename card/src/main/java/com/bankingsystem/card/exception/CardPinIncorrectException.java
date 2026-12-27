package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** A PIN that does not match the one stored for the card. */
public class CardPinIncorrectException extends ApiFailure {

    public CardPinIncorrectException(String message) {
        super(HttpStatus.FORBIDDEN, "CARD_PIN_INCORRECT", message);
    }
}
