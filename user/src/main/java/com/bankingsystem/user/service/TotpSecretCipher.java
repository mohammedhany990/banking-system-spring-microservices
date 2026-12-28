package com.bankingsystem.user.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.bankingsystem.contract.ServiceSecret;

/**
 * Keeps the authenticator setup key unreadable in the database.
 *
 * AES-256-GCM under a key taken from TOTP_SECRET_KEY, the same way the JWT secret is read: from
 * the environment, or from the file docker compose generates into the secrets volume on its first
 * start. The stored value carries a version prefix so a row written before this change is
 * recognisable, and {@link TotpSecretEncryption} rewrites those rows on boot. Nothing here logs a
 * key, and nothing hands one back once enrolment has finished.
 */
@Component
public class TotpSecretCipher {

    /** Marks a value this class wrote, so a key from an older version is recognisable. */
    static final String PREFIX = "v1:";

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public TotpSecretCipher(@Value("${banking.totp.secret-key:}") String configured) {
        this.key = new SecretKeySpec(sha256(ServiceSecret.require("TOTP_SECRET_KEY", configured, 32)), "AES");
    }

    /** The value to store for a setup key, or null when there is no key. */
    public String encrypt(String secret) {
        if (secret == null) {
            return null;
        }
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            byte[] sealed = cipher.doFinal(secret.getBytes(StandardCharsets.UTF_8));
            byte[] packed = new byte[iv.length + sealed.length];
            System.arraycopy(iv, 0, packed, 0, iv.length);
            System.arraycopy(sealed, 0, packed, iv.length, sealed.length);
            return PREFIX + Base64.getEncoder().encodeToString(packed);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot encrypt the authenticator setup key", e);
        }
    }

    /**
     * The setup key behind a stored value. A row written before this change has no prefix and comes
     * back as it is, so a sign-in is never lost to a backfill that has not reached it yet; the boot
     * backfill is what rewrites those rows.
     */
    public String decrypt(String stored) {
        if (stored == null || !isEncrypted(stored)) {
            return stored;
        }
        try {
            byte[] packed = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, packed, 0, IV_BYTES));
            byte[] plain = cipher.doFinal(packed, IV_BYTES, packed.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Cannot read the authenticator setup key stored for this account", e);
        }
    }

    public boolean isEncrypted(String stored) {
        return stored != null && stored.startsWith(PREFIX);
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
