package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** A payment that would take the card past its limit for the current day, week or month. */
public class CardPeriodLimitExceededException extends ApiFailure {

    public CardPeriodLimitExceededException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "CARD_PERIOD_LIMIT_EXCEEDED", message);
    }
}
