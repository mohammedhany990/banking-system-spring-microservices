package com.bankingsystem.user.service;

import java.time.Duration;

import feign.FeignException;
import feign.RetryableException;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.user.client.CustomerClient;
import com.bankingsystem.user.config.JwtService;
import com.bankingsystem.user.config.SignedInSession;
import com.bankingsystem.user.device.ClientDevice;
import com.bankingsystem.user.dto.ChangePasswordRequest;
import com.bankingsystem.user.dto.CustomerDto;
import com.bankingsystem.user.dto.LoginRequest;
import com.bankingsystem.user.dto.LoginResponse;
import com.bankingsystem.user.dto.RegisterRequest;
import com.bankingsystem.user.dto.RegisterResponse;
import com.bankingsystem.user.dto.ResendVerificationRequest;
import com.bankingsystem.user.dto.VerifyEmailRequest;
import com.bankingsystem.user.dto.TotpSetupResponse;
import com.bankingsystem.user.dto.UserResponse;
import com.bankingsystem.user.entity.DeviceSession;
import com.bankingsystem.user.entity.Role;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.exception.BankWorkRequiredException;
import com.bankingsystem.user.exception.EmailNotVerifiedException;
import com.bankingsystem.user.exception.EmailTakenException;
import com.bankingsystem.user.exception.EmailVerificationNotSentException;
import com.bankingsystem.user.exception.UsernameTakenException;
import com.bankingsystem.user.exception.InvalidTotpCodeException;
import com.bankingsystem.user.exception.TotpCodeReusedException;
import com.bankingsystem.user.exception.TotpPasswordInvalidException;
import com.bankingsystem.user.exception.TotpPasswordRequiredException;
import com.bankingsystem.user.exception.TotpRequiredException;
import com.bankingsystem.contract.ApiFailure;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.security.InternalCall;
import com.bankingsystem.user.entity.Role;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.exception.CustomerProfileUnavailableException;
import com.bankingsystem.user.exception.BankWorkRequiredException;
import com.bankingsystem.user.exception.TotpCodeReusedException;
import com.bankingsystem.user.exception.CurrentPasswordIncorrectException;
import com.bankingsystem.user.exception.EmailNotVerifiedException;
import com.bankingsystem.user.exception.EmailTakenException;
import com.bankingsystem.user.exception.EmailVerificationNotSentException;
import com.bankingsystem.user.exception.UsernameTakenException;
import com.bankingsystem.user.exception.InvalidTotpCodeException;
import com.bankingsystem.user.exception.PasswordConfirmationMismatchException;
import com.bankingsystem.user.exception.TotpRequiredException;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.WorldPolicy;
import com.bankingsystem.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    /**
     * How many times a call that never reached the customer service is tried. A caller keeps its
     * own copy of the registry and refreshes it on a timer, so a service can be registered and
     * still be invisible for a few seconds; the attempts grow to cover that gap.
     */
    private static final int PROFILE_ATTEMPTS = 4;

    /** The first wait between attempts; each attempt waits one more of these. */
    private static final Duration PROFILE_BACKOFF = Duration.ofSeconds(1);

    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final RefreshTokenService refreshTokenService;
    private final SessionService sessionService;
    private final SignInHistory signInHistory;
    private final SecurityNotice securityNotice;
    private final TotpService totpService;
    private final TotpSecretCipher totpSecretCipher;
    private final CustomerClient customerClient;
    private final AuditService auditService;
    private final SignInThrottle signInThrottle;
    private final TotpReplayGuard totpReplayGuard;
    private final EmailVerificationService emailVerificationService;

    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        String email = request.getEmail() == null ? "" : request.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new EmailTakenException(email);
        }

        User user = User.builder()
                .fullName(request.getFullName())
                .username(email)
                .email(email)
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.CUSTOMER)
                .emailVerified(false)
                .totpEnabled(false)
                .build();
        User savedUser = userRepository.saveAndFlush(user);
        auditService.record(savedUser, "REGISTER", "Account registered", "account_registered");

        String[] nameParts = request.getFullName().trim().split("\\s+", 2);
        CustomerDto customerRequest = CustomerDto.builder()
                .firstName(nameParts[0])
                .lastName(nameParts.length > 1 ? nameParts[1] : nameParts[0])
                .username(savedUser.getUsername())
                .email(savedUser.getEmail())
                .preferredLanguage(language(request.getLanguage()))
                .build();

        try {
            ApiResponse<CustomerDto> customerResponse = createCustomerProfile(customerRequest);
            if (customerResponse == null || !customerResponse.isSuccess() || customerResponse.getData() == null) {
                throw new IllegalStateException("Customer service rejected the profile");
            }
            savedUser.setCustomerId(customerResponse.getData().getId());
            savedUser = userRepository.save(savedUser);
        } catch (Exception e) {
            log.error("Customer profile provisioning failed for user {}", savedUser.getUsername(), e);
            throw new CustomerProfileUnavailableException();
        }

        EmailVerificationService.Issued issued;
        try {
            issued = emailVerificationService.issue(savedUser, language(request.getLanguage()), auditService.clientIp());
        } catch (EmailVerificationNotSentException notSent) {
            issued = new EmailVerificationService.Issued(false, java.time.Duration.ZERO, java.time.Duration.ZERO);
        }
        return RegisterResponse.builder()
                .email(savedUser.getEmail())
                .customerId(savedUser.getCustomerId())
                .verificationRequired(true)
                .codeSent(issued.codeSent())
                .codeExpiresInSeconds(issued.lifetime().toSeconds())
                .resendAfterSeconds(issued.resendAfter().toSeconds())
                .build();
    }

    @Transactional
    public LoginResponse verifyEmail(VerifyEmailRequest request, ClientDevice device) {
        User user = emailVerificationService.consume(request.getEmail(), request.getCode(), auditService.clientIp());
        user.setEmailVerified(true);
        User verified = userRepository.save(user);
        auditService.record(verified, "EMAIL_VERIFIED", "Email address confirmed", "email_verified");
        DeviceSession session = sessionService.open(verified, device);
        signInHistory.record(verified.getEmail(), verified, true, null, device);
        auditService.record(verified, "LOGIN_SUCCESS", "Signed in from " + device.label(), "signed_in_from",
                device.auditCode());
        return issueTokens(verified, session);
    }

    public RegisterResponse resendVerification(ResendVerificationRequest request) {
        EmailVerificationService.Issued issued = emailVerificationService.resend(request.getEmail(),
                request.getLanguage(), auditService.clientIp());
        return RegisterResponse.builder()
                .email(request.getEmail())
                .verificationRequired(true)
                .codeSent(issued.codeSent())
                .codeExpiresInSeconds(issued.lifetime().toSeconds())
                .resendAfterSeconds(issued.resendAfter().toSeconds())
                .build();
    }

    /**
     * Asks the customer service for the profile a new account needs.
     *
     * A service that has just started has not registered with the load balancer yet, and the call
     * is then refused before it leaves this service. That refusal is retried briefly, because a
     * person registering in that first minute should not be told to try again for a reason that
     * fixes itself. Only a refusal that never reached the customer service is retried: a request
     * that did arrive is never sent twice, so a retry cannot create a second profile.
     */
    private ApiResponse<CustomerDto> createCustomerProfile(CustomerDto customerRequest) {
        for (int attempt = 1; ; attempt++) {
            try {
                return customerClient.createCustomer(customerRequest);
            } catch (FeignException.ServiceUnavailable | RetryableException notRegisteredYet) {
                if (attempt >= PROFILE_ATTEMPTS) {
                    throw notRegisteredYet;
                }
                log.warn("Customer service is not reachable yet (attempt {} of {}); trying again",
                        attempt, PROFILE_ATTEMPTS);
                try {
                    Thread.sleep(PROFILE_BACKOFF.multipliedBy(attempt).toMillis());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw notRegisteredYet;
                }
            }
        }
    }

    /** The bank writes in two languages; anything else the reader sends counts as English. */
    private String language(String value) {
        return value != null && value.trim().toLowerCase(java.util.Locale.ROOT).startsWith("ar") ? "ar" : "en";
    }

    public LoginResponse login(LoginRequest request, ClientDevice device) {
        String identifier = request.getEmail();
        String clientIp = auditService.clientIp();
        refuseWhenThrottled(identifier, clientIp, null);

        User account = userRepository.findByEmailIgnoreCase(identifier).orElse(null);
        if (account == null) {
            signInThrottle.recordPasswordFailure(identifier, clientIp);
            signInHistory.record(identifier, null, false, "NO_ACCOUNT", device);
            auditService.record(null, identifier, "LOGIN_FAILED", "No account uses that email", "no_account_for_email");
            throw new BadCredentialsException("No account uses that email");
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    // The sign-in identifier is the email, and the email can change when a
                    // reviewed details request moves it. Authenticate with the address the
                    // account holds now, not the username it was created with.
                    new UsernamePasswordAuthenticationToken(account.getEmail(), request.getPassword()));
        } catch (AuthenticationException e) {
            if (e instanceof BadCredentialsException) {
                signInThrottle.recordPasswordFailure(identifier, clientIp);
            }
            signInHistory.record(identifier, account, false, failureCodeOf(e), device);
            auditService.record(account, "LOGIN_FAILED", "Wrong password", "wrong_password");
            throw e;
        }

        User user = (User) authentication.getPrincipal();
        signInThrottle.clearPasswordFailures(identifier);

        if (!user.isEmailVerified()) {
            signInHistory.record(identifier, user, false, "EMAIL_NOT_VERIFIED", device);
            auditService.record(user, "LOGIN_FAILED", "Email not verified", "email_not_verified");
            throw new EmailNotVerifiedException();
        }

        if (user.isTotpEnabled()) {
            if (request.getTotpCode() == null || request.getTotpCode().isBlank()) {
                throw new TotpRequiredException();
            }
            refuseWhenThrottled(identifier, clientIp, user.getId());
            try {
                verifyAuthenticatorCode(user, request.getTotpCode());
            } catch (InvalidTotpCodeException e) {
                signInHistory.record(identifier, user, false, "INVALID_TOTP_CODE", device);
                throw e;
            } catch (TotpCodeReusedException e) {
                signInHistory.record(identifier, user, false, "TOTP_CODE_REUSED", device);
                throw e;
            }
        }

        boolean newDevice = sessionService.isNewDevice(user.getId(), device);
        DeviceSession session = sessionService.open(user, device);
        signInHistory.record(identifier, user, true, null, device);
        auditService.record(user, "LOGIN_SUCCESS", "Signed in from " + device.label(), "signed_in_from",
                device.auditCode());
        if (newDevice) {
            securityNotice.newDevice(user, device.label(), device.roughLocation());
        }
        return issueTokens(user, session);
    }

    private void verifyAuthenticatorCode(User user, String code) {
        long step = totpService.matchedStep(totpSecretCipher.decrypt(user.getTotpSecret()), code);
        if (step < 0) {
            signInThrottle.recordTotpFailure(user.getId());
            auditService.record(user, "LOGIN_FAILED", "Wrong authenticator code", "wrong_authenticator_code");
            throw new InvalidTotpCodeException();
        }
        if (totpReplayGuard.alreadyUsed(user.getId(), step)) {
            signInThrottle.recordTotpFailure(user.getId());
            auditService.record(user, "LOGIN_FAILED", "Authenticator code already used", "authenticator_code_reused");
            throw new TotpCodeReusedException();
        }
        totpReplayGuard.remember(user.getId(), step);
        signInThrottle.clearTotpFailures(user.getId());
    }

    public LoginResponse refresh(String rawRefreshToken) {
        RefreshTokenService.IssuedToken rotated = refreshTokenService.rotate(rawRefreshToken);
        User user = rotated.entity().getUser();
        String accessToken = jwtService.generateAccessToken(user, rotated.entity().getSession() == null
                ? null
                : rotated.entity().getSession().getId());
        return LoginResponse.builder()
                .accessToken(accessToken)
                .refreshToken(rotated.rawToken())
                .tokenType("Bearer")
                .expiresInMs(jwtService.getAccessTokenMs())
                .username(user.getUsername())
                .role(user.getRole().name())
                .world(WorldPolicy.worldOf(user.getRole().name()))
                .customerId(user.getCustomerId())
                .totpEnabled(user.isTotpEnabled())
                .build();
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.endSessionOf(rawRefreshToken);
    }

    public UserResponse getProfile(User user) {
        return toResponse(userRepository.findById(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("User not found")));
    }

    /**
     * Starts an enrolment. The current password is required because a live token is enough to
     * reach this call, and without it whoever holds a stolen token could bind two-step sign-in to
     * their own authenticator and shut the owner out.
     */
    @Transactional
    public TotpSetupResponse setupTotp(User user, String password) {
        User managed = confirmWithPassword(user, password);
        String secret = totpService.generateSecret();
        managed.setTotpSecret(totpSecretCipher.encrypt(secret));
        managed.setTotpEnabled(false);
        userRepository.save(managed);
        return TotpSetupResponse.builder()
                .secret(secret)
                .otpAuthUrl(totpService.buildOtpAuthUrl("BankingSystem", managed.getUsername(), secret))
                .build();
    }

    @Transactional
    public void enableTotp(User user, String code, String password) {
        User managed = confirmWithPassword(user, password);
        if (managed.getTotpSecret() == null) {
            throw new IllegalArgumentException("Set up the authenticator first");
        }
        if (!totpService.verifyCode(totpSecretCipher.decrypt(managed.getTotpSecret()), code)) {
            throw new IllegalArgumentException("Invalid authenticator code");
        }
        managed.setTotpEnabled(true);
        userRepository.save(managed);
        auditService.record(managed, "TOTP_ENABLED", "Two-factor authentication enabled", "two_factor_enabled");
        securityNotice.twoFactorChanged(managed, true);
    }

    @Transactional
    public void disableTotp(User user, String code, String password) {
        User managed = confirmWithPassword(user, password);
        if (!managed.isTotpEnabled()) {
            return;
        }
        if (!totpService.verifyCode(totpSecretCipher.decrypt(managed.getTotpSecret()), code)) {
            throw new IllegalArgumentException("Invalid authenticator code");
        }
        managed.setTotpEnabled(false);
        managed.setTotpSecret(null);
        userRepository.save(managed);
        auditService.record(managed, "TOTP_DISABLED", "Two-factor authentication disabled", "two_factor_disabled");
        securityNotice.twoFactorChanged(managed, false);
    }

    /**
     * The account behind the caller's token, once the password that belongs to it has been
     * confirmed. A missing password and a wrong one are refused with codes of their own so the
     * screen can tell the two apart.
     */
    private User confirmWithPassword(User user, String password) {
        User managed = userRepository.findById(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (password == null || password.isBlank()) {
            throw new TotpPasswordRequiredException();
        }
        if (!passwordEncoder.matches(password, managed.getPassword())) {
            throw new TotpPasswordInvalidException();
        }
        return managed;
    }

    /**
     * Changing the password signs out every other device. That is the point of changing it: if
     * someone else is signed in, the new password is what pushes them out.
     */
    @Transactional
    public void changePassword(User user, ChangePasswordRequest request) {
        if (!request.getNewPassword().equals(request.getConfirmNewPassword())) {
            throw new PasswordConfirmationMismatchException();
        }
        User managed = userRepository.findById(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (!passwordEncoder.matches(request.getCurrentPassword(), managed.getPassword())) {
            throw new CurrentPasswordIncorrectException();
        }
        managed.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(managed);

        Long currentSession = SignedInSession.current();
        int ended = sessionService.endAllExcept(managed.getId(), currentSession);
        auditService.record(managed, "PASSWORD_CHANGED",
                ended == 0 ? "Password changed" : "Password changed, " + ended + " other session(s) signed out",
                ended == 0 ? "password_changed" : "password_changed_sessions", String.valueOf(ended));
        securityNotice.passwordChanged(managed);
    }

    private void refuseWhenThrottled(String identifier, String clientIp, Long userId) {
            try {
                if (userId == null) {
                    signInThrottle.checkPasswordAllowed(identifier, clientIp);
                } else {
                    signInThrottle.checkTotpAllowed(userId);
                }
            } catch (ApiFailure refusal) {
                auditService.record(userId, identifier, "LOGIN_FAILED", "Sign-in refused: " + refusal.getMessage(),
                        "sign_in_refused", null);
                throw refusal;
            }
        }

    @Transactional
    public void updateSignInAddress(Long customerId, String email) {
        AuthenticatedCaller caller = CallerContext.current();
        boolean bankWork = caller != null
                && (InternalCall.ROLE.equals(caller.role()) || "ADMIN".equals(caller.role()));
        if (!bankWork) {
            throw new BankWorkRequiredException();
        }
        if (customerId == null || !StringUtils.hasText(email)) {
            throw new IllegalArgumentException("A customer and a new sign-in address are required");
        }
        String address = email.trim();
        User user = userRepository.findByCustomerId(customerId)
                .orElseThrow(() -> new IllegalArgumentException("No sign-in account for customer " + customerId));
        if (address.equalsIgnoreCase(user.getEmail())) {
            return;
        }
        userRepository.findByEmailIgnoreCaseForUpdate(address).ifPresent(other -> {
            if (!other.getId().equals(user.getId())) {
                throw new EmailTakenException(address);
            }
        });
        user.setEmail(address);
        userRepository.save(user);
        auditService.record(user, "SIGN_IN_ADDRESS_CHANGED", "Sign-in address changed after a reviewed details request", "sign_in_address_changed");
    }

    private LoginResponse issueTokens(User user, DeviceSession session) {
        String accessToken = jwtService.generateAccessToken(user, session == null ? null : session.getId());
        RefreshTokenService.IssuedToken refresh = refreshTokenService.issue(user, session);
        return LoginResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refresh.rawToken())
                .tokenType("Bearer")
                .expiresInMs(jwtService.getAccessTokenMs())
                .username(user.getUsername())
                .role(user.getRole().name())
                .world(WorldPolicy.worldOf(user.getRole().name()))
                .customerId(user.getCustomerId())
                .totpEnabled(user.isTotpEnabled())
                .build();
    }

    private String failureCodeOf(AuthenticationException failure) {
        if (failure instanceof org.springframework.security.authentication.DisabledException) {
            return "ACCOUNT_SUSPENDED";
        }
        if (failure instanceof org.springframework.security.authentication.LockedException) {
            return "ACCOUNT_LOCKED";
        }
        return "INVALID_CREDENTIALS";
    }

    private UserResponse toResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .username(user.getUsername())
                .email(user.getEmail())
                .role(user.getRole())
                .customerId(user.getCustomerId())
                .active(user.isActive())
                .totpEnabled(user.isTotpEnabled())
                .build();
    }
}
