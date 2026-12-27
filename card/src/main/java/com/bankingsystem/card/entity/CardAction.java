package com.bankingsystem.card.entity;

/** Every change made to a card, recorded so the trail answers who did what and when. */
public enum CardAction {
    ISSUED,
    FROZEN,
    UNFROZEN,
    BLOCKED,
    CANCELLED,
    REPLACED,
    LIMITS_CHANGED,
    INTERNATIONAL_USE_ON,
    INTERNATIONAL_USE_OFF,
    PIN_CHANGED,
    PIN_ATTEMPT_FAILED,
    PIN_LOCKED,
    AUTHORISATION_APPROVED,
    AUTHORISATION_DECLINED
}
