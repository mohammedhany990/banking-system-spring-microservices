package com.bankingsystem.card.entity;

/** What the card service decided when a payment asked for the money. */
public enum AuthorisationOutcome {
    /** Written before the account is asked to pay, so money never moves without a row saying why. */
    PENDING,
    APPROVED,
    DECLINED
}
