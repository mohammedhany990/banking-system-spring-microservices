package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

/** Too many wrong PINs, so the PIN is refused until the lock lapses. */
public class CardPinLockedException extends ApiFailure {

    public CardPinLockedException(String message) {
        super(HttpStatus.LOCKED, "CARD_PIN_LOCKED", message);
    }
}
