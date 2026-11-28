package com.bankingsystem.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TotpServiceTest {

    private final TotpService totpService = new TotpService();

    @Test
    void rfc6238Vector() {
        String secret = TotpService.base32Encode("12345678901234567890".getBytes());
        assertEquals("287082", totpService.generateCode(secret, 1L));
    }

    @Test
    void generatedSecretsAreUniqueAndBase32() {
        String a = totpService.generateSecret();
        String b = totpService.generateSecret();
        assertNotEquals(a, b);
        assertTrue(a.matches("[A-Z2-7]+"));
        assertEquals(32, a.length());
    }

    @Test
    void currentCodeVerifiesAndGarbageFails() {
        String secret = totpService.generateSecret();
        long counter = java.time.Instant.now().getEpochSecond() / 30L;
        String code = totpService.generateCode(secret, counter);
        assertTrue(totpService.verifyCode(secret, code));
        assertFalse(totpService.verifyCode(secret, "abcdef"));
        assertFalse(totpService.verifyCode(secret, null));
        assertFalse(totpService.verifyCode(null, code));
    }
}
