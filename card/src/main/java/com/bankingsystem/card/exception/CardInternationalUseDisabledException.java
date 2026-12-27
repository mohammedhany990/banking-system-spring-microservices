package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** A payment in a currency other than the account's, on a card whose owner has not allowed that. */
public class CardInternationalUseDisabledException extends ApiFailure {

    public CardInternationalUseDisabledException(String message) {
        super(HttpStatus.FORBIDDEN, "CARD_INTERNATIONAL_USE_DISABLED", message);
    }
}
