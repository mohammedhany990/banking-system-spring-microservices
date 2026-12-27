package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** One payment larger than the card's per-transaction limit. */
public class CardTransactionLimitExceededException extends ApiFailure {

    public CardTransactionLimitExceededException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "CARD_TRANSACTION_LIMIT_EXCEEDED", message);
    }
}
