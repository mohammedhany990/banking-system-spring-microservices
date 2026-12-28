package com.bankingsystem.transaction.statement;

import java.util.Locale;

/**
 * The language a statement is printed in. The screen's own language decides it: a customer
 * reading the account in Arabic gets an Arabic statement, and the English screen gets English.
 */
public enum StatementLanguage {

    EN,
    AR;

    /** An explicit choice wins; otherwise the browser's language header; otherwise English. */
    public static StatementLanguage resolve(String requested, String acceptLanguage) {
        StatementLanguage explicit = parse(requested);
        if (explicit != null) {
            return explicit;
        }
        StatementLanguage negotiated = parse(acceptLanguage);
        return negotiated == null ? EN : negotiated;
    }

    private static StatementLanguage parse(String value) {
        if (value == null) {
            return null;
        }
        for (String part : value.trim().toLowerCase(Locale.ROOT).split("[,;]")) {
            String token = part.trim();
            int separator = token.indexOf('-');
            if (separator < 0) {
                separator = token.indexOf('_');
            }
            if (separator > 0) {
                token = token.substring(0, separator);
            }
            if ("ar".equals(token)) {
                return AR;
            }
            if ("en".equals(token)) {
                return EN;
            }
        }
        return null;
    }

    public boolean isArabic() {
        return this == AR;
    }
}
