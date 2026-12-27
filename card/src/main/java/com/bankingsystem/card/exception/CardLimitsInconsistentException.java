package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** A per-transaction limit above the period it has to fit inside. */
public class CardLimitsInconsistentException extends ApiFailure {

    public CardLimitsInconsistentException(String message) {
        super(HttpStatus.BAD_REQUEST, "CARD_LIMITS_INCONSISTENT", message);
    }
}
