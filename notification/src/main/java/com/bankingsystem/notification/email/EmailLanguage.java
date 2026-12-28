package com.bankingsystem.notification.email;

import java.util.Locale;

/**
 * The language one email is written in: the language the customer reads the bank in. The customer
 * record is where that is kept, and it is read for each email so a customer who switches language
 * starts getting the other one without telling anyone.
 */
public enum EmailLanguage {

    EN("en", "ltr"),
    AR("ar", "rtl");

    private final String code;
    private final String direction;

    EmailLanguage(String code, String direction) {
        this.code = code;
        this.direction = direction;
    }

    /** The value stored on the customer record and written on the html element. */
    public String code() {
        return code;
    }

    /** Which way this language reads, so the whole message is laid out in it. */
    public String direction() {
        return direction;
    }

    public boolean isArabic() {
        return this == AR;
    }

    /**
     * Whatever the record says, the email has a language: anything that is not Arabic is English,
     * which is what every message was before the bank had a second language.
     */
    public static EmailLanguage from(String value) {
        if (value == null) {
            return EN;
        }
        String cleaned = value.trim().toLowerCase(Locale.ROOT);
        return cleaned.startsWith("ar") ? AR : EN;
    }
}
