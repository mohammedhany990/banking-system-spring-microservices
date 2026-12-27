package com.bankingsystem.security;

/**
 * How one service tells another that a call is the bank's own work rather than a person's: the
 * scheduled run of a standing order has no user behind it, and registration has to create a
 * customer before that customer exists to sign in.
 *
 * The header carries a secret both sides hold. The gateway removes it from anything arriving from
 * outside, so a person cannot borrow the bank's identity by sending it.
 */
public final class InternalCall {

    public static final String HEADER = "X-Internal-Service-Token";

    /** The role the caller carries while acting as the bank itself. */
    public static final String ROLE = "SERVICE";

    private InternalCall() {
    }
}
