package com.bankingsystem.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.bankingsystem.user.client.CustomerClient;
import com.bankingsystem.user.config.JwtService;
import com.bankingsystem.user.dto.TotpSetupResponse;
import com.bankingsystem.user.entity.Role;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.exception.TotpPasswordInvalidException;
import com.bankingsystem.user.exception.TotpPasswordRequiredException;
import com.bankingsystem.user.repository.UserRepository;

class UserServiceTotpTest {

    private static final String PASSWORD = "Passw0rd!123";
    private static final String HASH = "a-hash";
    private static final String SECRET = "JBSWY3DPEHPK3PXP";

    private final UserRepository users = mock(UserRepository.class);
    private final BCryptPasswordEncoder passwords = mock(BCryptPasswordEncoder.class);
    private final TotpService totp = mock(TotpService.class);
    private final TotpSecretCipher cipher = mock(TotpSecretCipher.class);
    private final AuditService audit = mock(AuditService.class);

    private final UserService service = new UserService(users, mock(JwtService.class), passwords,
            mock(AuthenticationManager.class), mock(RefreshTokenService.class), mock(SessionService.class),
            mock(SignInHistory.class), mock(SecurityNotice.class), totp, cipher,
            mock(CustomerClient.class), audit, mock(SignInThrottle.class), mock(TotpReplayGuard.class),
            mock(EmailVerificationService.class));

    private final User caller = User.builder().id(9L).username("journey").build();
    private final User account = User.builder()
            .id(9L)
            .username("journey")
            .email("journey@example.com")
            .password(HASH)
            .role(Role.CUSTOMER)
            .totpEnabled(false)
            .build();

    @BeforeEach
    void theAccountExists() {
        when(users.findById(9L)).thenReturn(Optional.of(account));
        when(cipher.encrypt(SECRET)).thenReturn("v1:sealed");
        when(cipher.decrypt("v1:sealed")).thenReturn(SECRET);
    }

    @Test
    void settingUpWithoutThePasswordIsRefused() {
        assertThrows(TotpPasswordRequiredException.class, () -> service.setupTotp(caller, null));
        assertThrows(TotpPasswordRequiredException.class, () -> service.setupTotp(caller, "  "));

        verifyNoInteractions(totp);
        verify(users, never()).save(any());
    }

    @Test
    void settingUpWithTheWrongPasswordIsRefused() {
        when(passwords.matches("not-it", HASH)).thenReturn(false);

        assertThrows(TotpPasswordInvalidException.class, () -> service.setupTotp(caller, "not-it"));

        verifyNoInteractions(totp);
        verify(users, never()).save(any());
    }

    @Test
    void settingUpWithThePasswordHandsBackTheKeyOnceAndStoresItSealed() {
        when(passwords.matches(PASSWORD, HASH)).thenReturn(true);
        when(totp.generateSecret()).thenReturn(SECRET);
        when(totp.buildOtpAuthUrl("BankingSystem", "journey", SECRET)).thenReturn("otpauth://totp/x");

        TotpSetupResponse response = service.setupTotp(caller, PASSWORD);

        assertEquals(SECRET, response.getSecret());
        assertEquals("otpauth://totp/x", response.getOtpAuthUrl());
        assertEquals("v1:sealed", account.getTotpSecret());
        verify(users).save(account);
    }

    @Test
    void enablingNeedsThePasswordToo() {
        account.setTotpSecret("v1:sealed");

        assertThrows(TotpPasswordRequiredException.class, () -> service.enableTotp(caller, "123456", null));
        assertFalse(account.isTotpEnabled());

        when(passwords.matches(PASSWORD, HASH)).thenReturn(true);
        when(totp.verifyCode(SECRET, "123456")).thenReturn(true);
        service.enableTotp(caller, "123456", PASSWORD);

        assertTrue(account.isTotpEnabled());
        verify(audit).record(account, "TOTP_ENABLED", "Two-factor authentication enabled", "two_factor_enabled");
    }

    @Test
    void enablingWithAWrongPasswordNeverReachesTheCode() {
        account.setTotpSecret("v1:sealed");
        when(passwords.matches("not-it", HASH)).thenReturn(false);

        assertThrows(TotpPasswordInvalidException.class, () -> service.enableTotp(caller, "123456", "not-it"));

        verify(totp, never()).verifyCode(any(), any());
        assertFalse(account.isTotpEnabled());
    }

    @Test
    void disablingNeedsThePasswordAndClearsTheStoredKey() {
        account.setTotpSecret("v1:sealed");
        account.setTotpEnabled(true);
        when(passwords.matches(PASSWORD, HASH)).thenReturn(true);
        when(totp.verifyCode(SECRET, "123456")).thenReturn(true);

        assertThrows(TotpPasswordRequiredException.class, () -> service.disableTotp(caller, "123456", null));
        assertTrue(account.isTotpEnabled());

        service.disableTotp(caller, "123456", PASSWORD);

        assertFalse(account.isTotpEnabled());
        assertNull(account.getTotpSecret());
        verify(audit).record(account, "TOTP_DISABLED", "Two-factor authentication disabled", "two_factor_disabled");
    }
}
