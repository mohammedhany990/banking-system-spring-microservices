package com.bankingsystem.contract;

import java.math.BigDecimal;
import java.util.Locale;

public final class MoneyText {

    private MoneyText() {
    }

    public static String amount(BigDecimal amount) {
        if (amount == null) {
            return "";
        }
        return String.format(Locale.US, "%,.2f", amount);
    }
}
