package com.bankingsystem.user.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.bankingsystem.user.client.CustomerClient;
import com.bankingsystem.user.config.JwtService;
import com.bankingsystem.user.dto.LoginRequest;
import com.bankingsystem.user.dto.LoginResponse;
import com.bankingsystem.user.entity.Role;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.exception.AccountLockedException;
import com.bankingsystem.user.exception.InvalidTotpCodeException;
import com.bankingsystem.user.exception.TotpCodeReusedException;
import com.bankingsystem.user.repository.UserRepository;
import com.bankingsystem.user.entity.DeviceSession;
import com.bankingsystem.user.device.ClientDevice;

class UserServiceLoginTest {

    private static final String IP = "203.0.113.9";
    private static final String PASSWORD = "Passw0rd!123";

    private final UserRepository users = mock(UserRepository.class);
    private final JwtService jwt = mock(JwtService.class);
    private final AuthenticationManager authentication = mock(AuthenticationManager.class);
    private final RefreshTokenService refreshTokens = mock(RefreshTokenService.class);
    private final TotpService totp = mock(TotpService.class);
    private final TotpSecretCipher cipher = mock(TotpSecretCipher.class);
    private final AuditService audit = mock(AuditService.class);
    private final SignInThrottle throttle = mock(SignInThrottle.class);
    private final TotpReplayGuard replayGuard = mock(TotpReplayGuard.class);
    private final SessionService sessions = mock(SessionService.class);
    private final SignInHistory history = mock(SignInHistory.class);
    private final SecurityNotice notices = mock(SecurityNotice.class);
    private final EmailVerificationService verification = mock(EmailVerificationService.class);

    private final UserService service = new UserService(users, jwt, mock(BCryptPasswordEncoder.class), authentication,
            refreshTokens, sessions, history, notices, totp, cipher, mock(CustomerClient.class), audit, throttle,
            replayGuard, verification);

    private static final ClientDevice DEVICE = new ClientDevice("Chrome on Linux", "Africa/Cairo", "203.0.113.9");

    @BeforeEach
    void theCallerHasAnAddress() {
        when(audit.clientIp()).thenReturn(IP);
        when(cipher.decrypt("SECRET")).thenReturn("SECRET");
    }

    @Test
    void aWrongPasswordIsCountedAndRecorded() {
        User account = account(false);
        when(users.findByEmailIgnoreCase("journey@example.com")).thenReturn(Optional.of(account));
        when(authentication.authenticate(any())).thenThrow(new BadCredentialsException("Wrong password"));

        assertThrows(BadCredentialsException.class, () -> service.login(request("journey@example.com", PASSWORD, null), DEVICE));

        verify(throttle).recordPasswordFailure("journey@example.com", IP);
        verify(audit).record(account, "LOGIN_FAILED", "Wrong password", "wrong_password");
    }

    @Test
    void anIdentifierNobodyUsesIsCountedAndRecorded() {
        when(users.findByEmailIgnoreCase("ghost@example.com")).thenReturn(Optional.empty());

        assertThrows(BadCredentialsException.class, () -> service.login(request("ghost@example.com", PASSWORD, null), DEVICE));

        verify(throttle).recordPasswordFailure("ghost@example.com", IP);
        verify(audit).record(null, "ghost@example.com", "LOGIN_FAILED", "No account uses that email",
                "no_account_for_email");
        verifyNoInteractions(authentication);
    }

    @Test
    void aLockedAccountNeverReachesThePasswordCheck() {
        doThrow(new AccountLockedException("15 minutes")).when(throttle).checkPasswordAllowed("journey@example.com", IP);

        assertThrows(AccountLockedException.class, () -> service.login(request("journey@example.com", PASSWORD, null), DEVICE));

        verifyNoInteractions(users, authentication);
        ArgumentCaptor<String> details = ArgumentCaptor.forClass(String.class);
        verify(audit).record(org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.eq("journey@example.com"),
                org.mockito.ArgumentMatchers.eq("LOGIN_FAILED"), details.capture(),
                org.mockito.ArgumentMatchers.eq("sign_in_refused"), org.mockito.ArgumentMatchers.isNull());
        assertTrue(details.getValue().startsWith("Sign-in refused"));
    }

    @Test
    void aWrongAuthenticatorCodeIsCountedAndRecorded() {
        User account = account(true);
        signedIn(account);
        when(totp.matchedStep("SECRET", "000000")).thenReturn(-1L);

        assertThrows(InvalidTotpCodeException.class, () -> service.login(request("journey@example.com", PASSWORD, "000000"), DEVICE));

        verify(throttle).recordTotpFailure(9L);
        verify(audit).record(account, "LOGIN_FAILED", "Wrong authenticator code", "wrong_authenticator_code");
    }

    @Test
    void anAuthenticatorCodeThatWasAlreadyUsedIsRefused() {
        User account = account(true);
        signedIn(account);
        when(totp.matchedStep("SECRET", "123456")).thenReturn(42L);
        when(replayGuard.alreadyUsed(9L, 42L)).thenReturn(true);

        assertThrows(TotpCodeReusedException.class, () -> service.login(request("journey@example.com", PASSWORD, "123456"), DEVICE));

        verify(throttle).recordTotpFailure(9L);
        verify(audit).record(account, "LOGIN_FAILED", "Authenticator code already used", "authenticator_code_reused");
        verify(replayGuard, never()).remember(9L, 42L);
    }

    @Test
    void aFreshAuthenticatorCodeIsRememberedAndTheSignInGoesThrough() {
        User account = account(true);
        signedIn(account);
        when(totp.matchedStep("SECRET", "123456")).thenReturn(42L);
        when(replayGuard.alreadyUsed(9L, 42L)).thenReturn(false);
        DeviceSession session = mock(DeviceSession.class);
        when(session.getId()).thenReturn(77L);
        when(sessions.isNewDevice(9L, DEVICE)).thenReturn(true);
        when(sessions.open(account, DEVICE)).thenReturn(session);
        when(jwt.generateAccessToken(account, 77L)).thenReturn("an-access-token");
        when(jwt.getAccessTokenMs()).thenReturn(900_000L);
        when(refreshTokens.issue(account, session)).thenReturn(new RefreshTokenService.IssuedToken("a-refresh-token", null));

        LoginResponse response = service.login(request("journey@example.com", PASSWORD, "123456"), DEVICE);

        assertTrue(response.getAccessToken().equals("an-access-token"));
        verify(replayGuard).remember(9L, 42L);
        verify(throttle).clearPasswordFailures("journey@example.com");
        verify(throttle).clearTotpFailures(9L);
        verify(audit).record(account, "LOGIN_SUCCESS", "Signed in from Chrome on Linux", "signed_in_from",
                "Chrome on Linux");
    }

    @Test
    void anAccountThatNeverConfirmedItsEmailGetsNoSession() {
        User unconfirmed = account(false);
        unconfirmed.setEmailVerified(false);
        when(users.findByEmailIgnoreCase("journey@example.com")).thenReturn(Optional.of(unconfirmed));
        Authentication authenticated = mock(Authentication.class);
        when(authenticated.getPrincipal()).thenReturn(unconfirmed);
        when(authentication.authenticate(any())).thenReturn(authenticated);

        assertThrows(com.bankingsystem.user.exception.EmailNotVerifiedException.class,
                () -> service.login(request("journey@example.com", PASSWORD, null), DEVICE));

        verify(sessions, never()).open(any(), any());
        verify(refreshTokens, never()).issue(any(), any());
        verify(jwt, never()).generateAccessToken(any(), any());
        verify(audit).record(unconfirmed, "LOGIN_FAILED", "Email not verified", "email_not_verified");
    }

    private void signedIn(User account) {
        when(users.findByEmailIgnoreCase("journey@example.com")).thenReturn(Optional.of(account));
        Authentication authenticated = mock(Authentication.class);
        when(authenticated.getPrincipal()).thenReturn(account);
        when(authentication.authenticate(any())).thenReturn(authenticated);
    }

    private User account(boolean withTotp) {
        return User.builder()
                .id(9L)
                .username("journey")
                .email("journey@example.com")
                .password("a-hash")
                .role(Role.CUSTOMER)
                .emailVerified(true)
                .totpEnabled(withTotp)
                .totpSecret(withTotp ? "SECRET" : null)
                .build();
    }

    private LoginRequest request(String email, String password, String totpCode) {
        return LoginRequest.builder()
                .email(email)
                .password(password)
                .totpCode(totpCode)
                .build();
    }
}
