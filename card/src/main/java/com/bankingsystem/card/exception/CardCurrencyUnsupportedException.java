package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** A currency this demo bank has no rate for, so it cannot value the payment. */
public class CardCurrencyUnsupportedException extends ApiFailure {

    public CardCurrencyUnsupportedException(String message) {
        super(HttpStatus.BAD_REQUEST, "CARD_CURRENCY_UNSUPPORTED", message);
    }
}
