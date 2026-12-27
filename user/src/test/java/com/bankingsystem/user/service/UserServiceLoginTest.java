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

class UserServiceLoginTest {

    private static final String IP = "203.0.113.9";
    private static final String PASSWORD = "Passw0rd!123";

    private final UserRepository users = mock(UserRepository.class);
    private final JwtService jwt = mock(JwtService.class);
    private final AuthenticationManager authentication = mock(AuthenticationManager.class);
    private final RefreshTokenService refreshTokens = mock(RefreshTokenService.class);
    private final TotpService totp = mock(TotpService.class);
    private final AuditService audit = mock(AuditService.class);
    private final SignInThrottle throttle = mock(SignInThrottle.class);
    private final TotpReplayGuard replayGuard = mock(TotpReplayGuard.class);

    private final UserService service = new UserService(users, jwt, mock(BCryptPasswordEncoder.class), authentication,
            refreshTokens, totp, mock(CustomerClient.class), audit, throttle, replayGuard);

    @BeforeEach
    void theCallerHasAnAddress() {
        when(audit.clientIp()).thenReturn(IP);
    }

    @Test
    void aWrongPasswordIsCountedAndRecorded() {
        User account = account(false);
        when(users.findByUsername("journey")).thenReturn(Optional.of(account));
        when(authentication.authenticate(any())).thenThrow(new BadCredentialsException("Wrong password"));

        assertThrows(BadCredentialsException.class, () -> service.login(request("journey", PASSWORD, null)));

        verify(throttle).recordPasswordFailure("journey", IP);
        verify(audit).record(account, "LOGIN_FAILED", "Wrong password");
    }

    @Test
    void anIdentifierNobodyUsesIsCountedAndRecorded() {
        when(users.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThrows(BadCredentialsException.class, () -> service.login(request("ghost", PASSWORD, null)));

        verify(throttle).recordPasswordFailure("ghost", IP);
        verify(audit).record(null, "ghost", "LOGIN_FAILED", "No account uses that identifier");
        verifyNoInteractions(authentication);
    }

    @Test
    void aLockedAccountNeverReachesThePasswordCheck() {
        doThrow(new AccountLockedException("15 minutes")).when(throttle).checkPasswordAllowed("journey", IP);

        assertThrows(AccountLockedException.class, () -> service.login(request("journey", PASSWORD, null)));

        verifyNoInteractions(users, authentication);
        ArgumentCaptor<String> details = ArgumentCaptor.forClass(String.class);
        verify(audit).record(org.mockito.ArgumentMatchers.isNull(), org.mockito.ArgumentMatchers.eq("journey"),
                org.mockito.ArgumentMatchers.eq("LOGIN_FAILED"), details.capture());
        assertTrue(details.getValue().startsWith("Sign-in refused"));
    }

    @Test
    void aWrongAuthenticatorCodeIsCountedAndRecorded() {
        User account = account(true);
        signedIn(account);
        when(totp.matchedStep("SECRET", "000000")).thenReturn(-1L);

        assertThrows(InvalidTotpCodeException.class, () -> service.login(request("journey", PASSWORD, "000000")));

        verify(throttle).recordTotpFailure(9L);
        verify(audit).record(account, "LOGIN_FAILED", "Wrong authenticator code");
    }

    @Test
    void anAuthenticatorCodeThatWasAlreadyUsedIsRefused() {
        User account = account(true);
        signedIn(account);
        when(totp.matchedStep("SECRET", "123456")).thenReturn(42L);
        when(replayGuard.alreadyUsed(9L, 42L)).thenReturn(true);

        assertThrows(TotpCodeReusedException.class, () -> service.login(request("journey", PASSWORD, "123456")));

        verify(throttle).recordTotpFailure(9L);
        verify(audit).record(account, "LOGIN_FAILED", "Authenticator code already used");
        verify(replayGuard, never()).remember(9L, 42L);
    }

    @Test
    void aFreshAuthenticatorCodeIsRememberedAndTheSignInGoesThrough() {
        User account = account(true);
        signedIn(account);
        when(totp.matchedStep("SECRET", "123456")).thenReturn(42L);
        when(replayGuard.alreadyUsed(9L, 42L)).thenReturn(false);
        when(jwt.generateAccessToken(account)).thenReturn("an-access-token");
        when(jwt.getAccessTokenMs()).thenReturn(900_000L);
        when(refreshTokens.issue(account)).thenReturn(new RefreshTokenService.IssuedToken("a-refresh-token", null));

        LoginResponse response = service.login(request("journey", PASSWORD, "123456"));

        assertTrue(response.getAccessToken().equals("an-access-token"));
        verify(replayGuard).remember(9L, 42L);
        verify(throttle).clearPasswordFailures("journey");
        verify(throttle).clearTotpFailures(9L);
        verify(audit).record(account, "LOGIN_SUCCESS", "Logged in");
    }

    private void signedIn(User account) {
        when(users.findByUsername("journey")).thenReturn(Optional.of(account));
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
                .totpEnabled(withTotp)
                .totpSecret(withTotp ? "SECRET" : null)
                .build();
    }

    private LoginRequest request(String username, String password, String totpCode) {
        return LoginRequest.builder()
                .username(username)
                .password(password)
                .totpCode(totpCode)
                .build();
    }
}
