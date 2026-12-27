package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** The account behind the card could not pay, for example because the money was not there. */
public class CardPaymentDeclinedException extends ApiFailure {

    public CardPaymentDeclinedException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "CARD_PAYMENT_DECLINED", message);
    }
}
