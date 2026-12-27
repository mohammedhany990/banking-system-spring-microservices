package com.bankingsystem.customer.helper;

/**
 * The reasons the bank writes itself when it closes a request, as stable codes rather than
 * English sentences: a screen turns them into the reader's language. An administrator who types
 * their own reason is stored as typed, and the screens show those words unchanged.
 */
public final class DecisionReason {

    public static final String CANCELLED_BY_CUSTOMER = "CANCELLED_BY_CUSTOMER";
    public static final String WITHDRAWN_BY_CUSTOMER = "WITHDRAWN_BY_CUSTOMER";
    public static final String REJECTED_BY_BANK = "REJECTED_BY_BANK";

    private DecisionReason() {
    }
}
