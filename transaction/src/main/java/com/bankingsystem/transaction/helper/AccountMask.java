package com.bankingsystem.transaction.helper;

/**
 * The one mask for an account number in anything a customer reads.
 *
 * <p>It was written out in six places before this, so one edit in one of them was all it would have
 * taken for the same bank to show two different masks. Nothing here decides what is safe to show;
 * it only decides how a masked number looks, and every notice and statement asks it.
 */
public final class AccountMask {

    private AccountMask() {
    }

    public static String of(String accountNumber) {
        if (accountNumber == null) {
            return null;
        }
        if (accountNumber.length() <= 4) {
            return accountNumber;
        }
        return "****" + accountNumber.substring(accountNumber.length() - 4);
    }
}
