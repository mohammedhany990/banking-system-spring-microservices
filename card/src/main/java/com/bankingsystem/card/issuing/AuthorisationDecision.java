package com.bankingsystem.card.issuing;

/** What the card service answers a payment: approved, or declined for a stated reason. */
public record AuthorisationDecision(boolean approved, String declineCode) {

    public static AuthorisationDecision approve() {
        return new AuthorisationDecision(true, null);
    }

    public static AuthorisationDecision decline(String declineCode) {
        return new AuthorisationDecision(false, declineCode);
    }
}
