package com.bankingsystem.customer.helper;

import java.util.Locale;

/**
 * The language a request was filed in, read from the browser's Accept-Language header. Only the
 * two languages the bank writes in exist here; anything else is English.
 */
public final class RequestLanguage {

    public static final String ENGLISH = "en";
    public static final String ARABIC = "ar";

    private RequestLanguage() {
    }

    public static String of(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return ENGLISH;
        }
        for (String part : acceptLanguage.split(",")) {
            String tag = part.split(";")[0].trim().toLowerCase(Locale.ROOT);
            if (tag.startsWith(ARABIC)) {
                return ARABIC;
            }
            if (tag.startsWith(ENGLISH)) {
                return ENGLISH;
            }
        }
        return ENGLISH;
    }

    public static boolean isArabic(String language) {
        return ARABIC.equals(language);
    }
}
