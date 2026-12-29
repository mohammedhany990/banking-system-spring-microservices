package com.bankingsystem.transaction.helper;

import java.math.BigDecimal;

/**
 * When a transfer has to come with a code.
 *
 * A customer may ask for a code on every transfer, and the bank asks for one by itself above a
 * ceiling of its own: money leaving an account on a single request with nothing else is not a
 * thing a bank does. The ceiling is configuration on the server, and the answer is worked out
 * here rather than by a screen, so a caller cannot step around it by using another endpoint.
 */
public final class TransferCodeRule {

    private TransferCodeRule() {
    }

    public static boolean requiresCode(boolean customerAsked, BigDecimal amount, BigDecimal ceiling) {
        if (customerAsked) {
            return true;
        }
        return ceiling != null && amount != null && amount.compareTo(ceiling) > 0;
    }
}
