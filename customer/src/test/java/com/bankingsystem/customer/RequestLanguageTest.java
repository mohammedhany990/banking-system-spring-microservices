package com.bankingsystem.customer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.bankingsystem.customer.helper.RequestLanguage;

class RequestLanguageTest {

    @Test
    void aBrowserAskingForArabicGetsArabic() {
        assertEquals("ar", RequestLanguage.of("ar"));
        assertEquals("ar", RequestLanguage.of("ar-EG,ar;q=0.9,en-US;q=0.8"));
        assertEquals("ar", RequestLanguage.of("AR-eg"));
    }

    @Test
    void theFirstLanguageTheBrowserAsksForWins() {
        assertEquals("en", RequestLanguage.of("en-GB,en;q=0.9,ar;q=0.8"));
    }

    @Test
    void anythingElseIsEnglish() {
        assertEquals("en", RequestLanguage.of(null));
        assertEquals("en", RequestLanguage.of("  "));
        assertEquals("en", RequestLanguage.of("fr-FR,fr;q=0.9"));
    }
}
