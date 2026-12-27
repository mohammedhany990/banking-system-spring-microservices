package com.bankingsystem.account.entity;

/**
 * Where an account is in the opening process. A bank opens an account after a person has looked
 * at it, not the moment the form is submitted, so the state is part of the account rather than
 * something inferred later.
 */
public enum AccountOpeningStatus {
    OPEN,
    PENDING_REVIEW,
    REJECTED
}
