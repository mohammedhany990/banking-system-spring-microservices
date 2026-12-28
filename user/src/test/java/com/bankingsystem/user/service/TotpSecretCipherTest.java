package com.bankingsystem.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TotpSecretCipherTest {

    private static final String SECRET_KEY = "0123456789abcdef0123456789abcdef0123456789abcdef";

    private final TotpSecretCipher cipher = new TotpSecretCipher(SECRET_KEY);

    @Test
    void aStoredKeyComesBackOnlyThroughTheCipher() {
        String stored = cipher.encrypt("JBSWY3DPEHPK3PXP");

        assertTrue(stored.startsWith(TotpSecretCipher.PREFIX));
        assertFalse(stored.contains("JBSWY3DPEHPK3PXP"));
        assertEquals("JBSWY3DPEHPK3PXP", cipher.decrypt(stored));
    }

    @Test
    void theSameKeyTwiceIsTwoDifferentValues() {
        assertNotEquals(cipher.encrypt("JBSWY3DPEHPK3PXP"), cipher.encrypt("JBSWY3DPEHPK3PXP"));
    }

    @Test
    void aKeyFromBeforeThisChangeIsStillReadable() {
        assertFalse(cipher.isEncrypted("JBSWY3DPEHPK3PXP"));
        assertEquals("JBSWY3DPEHPK3PXP", cipher.decrypt("JBSWY3DPEHPK3PXP"));
    }

    @Test
    void aTamperedValueIsRefusedRatherThanGuessed() {
        String stored = cipher.encrypt("JBSWY3DPEHPK3PXP");
        int at = TotpSecretCipher.PREFIX.length() + 10;
        char flipped = stored.charAt(at) == 'A' ? 'B' : 'A';
        String tampered = stored.substring(0, at) + flipped + stored.substring(at + 1);

        assertThrows(IllegalStateException.class, () -> cipher.decrypt(tampered));
    }

    @Test
    void anotherKeyCannotReadIt() {
        String stored = cipher.encrypt("JBSWY3DPEHPK3PXP");
        TotpSecretCipher other = new TotpSecretCipher("ffffffffffffffffffffffffffffffffffffffffffffffff");

        assertThrows(IllegalStateException.class, () -> other.decrypt(stored));
    }

    @Test
    void noSecretMeansNothingToStore() {
        assertNull(cipher.encrypt(null));
    }

    @Test
    void theServiceWillNotStartWithoutAKey() {
        assertThrows(IllegalStateException.class, () -> new TotpSecretCipher(""));
        assertThrows(IllegalStateException.class, () -> new TotpSecretCipher("too-short"));
    }
}
