package com.bankingsystem.user.service;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.user.client.CustomerClient;
import com.bankingsystem.user.config.JwtService;
import com.bankingsystem.user.dto.ChangePasswordRequest;
import com.bankingsystem.user.dto.CustomerDto;
import com.bankingsystem.user.dto.LoginRequest;
import com.bankingsystem.user.dto.LoginResponse;
import com.bankingsystem.user.dto.RegisterRequest;
import com.bankingsystem.user.dto.TotpSetupResponse;
import com.bankingsystem.user.dto.UserResponse;
import com.bankingsystem.user.entity.Role;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.exception.BankWorkRequiredException;
import com.bankingsystem.user.exception.EmailTakenException;
import com.bankingsystem.user.exception.UsernameTakenException;
import com.bankingsystem.user.exception.InvalidTotpCodeException;
import com.bankingsystem.user.exception.TotpCodeReusedException;
import com.bankingsystem.user.exception.TotpRequiredException;
import com.bankingsystem.contract.ApiFailure;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.security.InternalCall;
import com.bankingsystem.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final RefreshTokenService refreshTokenService;
    private final TotpService totpService;
    private final CustomerClient customerClient;
    private final AuditService auditService;
    private final SignInThrottle signInThrottle;
    private final TotpReplayGuard totpReplayGuard;

    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new UsernameTakenException(request.getUsername());
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new EmailTakenException(request.getEmail());
        }

        User user = User.builder()
                .fullName(request.getFullName())
                .username(request.getUsername())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.CUSTOMER)
                .totpEnabled(false)
                .build();
        User savedUser = userRepository.saveAndFlush(user);
        auditService.record(savedUser, "REGISTER", "Account registered");

        String[] nameParts = request.getFullName().trim().split("\\s+", 2);
        CustomerDto customerRequest = CustomerDto.builder()
                .firstName(nameParts[0])
                .lastName(nameParts.length > 1 ? nameParts[1] : nameParts[0])
                .username(savedUser.getUsername())
                .email(savedUser.getEmail())
                .build();

        try {
            ApiResponse<CustomerDto> customerResponse = customerClient.createCustomer(customerRequest);
            if (customerResponse == null || !customerResponse.isSuccess() || customerResponse.getData() == null) {
                throw new IllegalStateException("Customer service rejected the profile");
            }
            savedUser.setCustomerId(customerResponse.getData().getId());
            savedUser = userRepository.save(savedUser);
        } catch (Exception e) {
            log.error("Customer profile provisioning failed for user {}", savedUser.getUsername(), e);
            throw new IllegalStateException("Could not create the customer profile. Please try again later.");
        }

        return toResponse(savedUser);
    }

    public LoginResponse login(LoginRequest request) {
        String identifier = request.getUsername();
        String clientIp = auditService.clientIp();
        refuseWhenThrottled(identifier, clientIp, null);

        User account = userRepository.findByUsername(identifier).orElse(null);
        if (account == null) {
            signInThrottle.recordPasswordFailure(identifier, clientIp);
            auditService.record(null, identifier, "LOGIN_FAILED", "No account uses that identifier");
            throw new BadCredentialsException("No account uses that identifier");
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(account.getUsername(), request.getPassword()));
        } catch (BadCredentialsException e) {
            signInThrottle.recordPasswordFailure(identifier, clientIp);
            auditService.record(account, "LOGIN_FAILED", "Wrong password");
            throw e;
        }

        User user = (User) authentication.getPrincipal();
        signInThrottle.clearPasswordFailures(identifier);

        if (user.isTotpEnabled()) {
            if (request.getTotpCode() == null || request.getTotpCode().isBlank()) {
                throw new TotpRequiredException();
            }
            refuseWhenThrottled(identifier, clientIp, user.getId());
            verifyAuthenticatorCode(user, request.getTotpCode());
        }

        auditService.record(user, "LOGIN_SUCCESS", "Logged in");
        return issueTokens(user);
    }

    private void refuseWhenThrottled(String identifier, String clientIp, Long userId) {
        try {
            if (userId == null) {
                signInThrottle.checkPasswordAllowed(identifier, clientIp);
            } else {
                signInThrottle.checkTotpAllowed(userId);
            }
        } catch (ApiFailure refusal) {
            auditService.record(userId, identifier, "LOGIN_FAILED", "Sign-in refused: " + refusal.getMessage());
            throw refusal;
        }
    }

    private void verifyAuthenticatorCode(User user, String code) {
        long step = totpService.matchedStep(user.getTotpSecret(), code);
        if (step < 0) {
            signInThrottle.recordTotpFailure(user.getId());
            auditService.record(user, "LOGIN_FAILED", "Wrong authenticator code");
            throw new InvalidTotpCodeException();
        }
        if (totpReplayGuard.alreadyUsed(user.getId(), step)) {
            signInThrottle.recordTotpFailure(user.getId());
            auditService.record(user, "LOGIN_FAILED", "Authenticator code already used");
            throw new TotpCodeReusedException();
        }
        totpReplayGuard.remember(user.getId(), step);
        signInThrottle.clearTotpFailures(user.getId());
    }

    public LoginResponse refresh(String rawRefreshToken) {
        RefreshTokenService.IssuedToken rotated = refreshTokenService.rotate(rawRefreshToken);
        User user = rotated.entity().getUser();
        String accessToken = jwtService.generateAccessToken(user);
        return LoginResponse.builder()
                .accessToken(accessToken)
                .refreshToken(rotated.rawToken())
                .tokenType("Bearer")
                .expiresInMs(jwtService.getAccessTokenMs())
                .username(user.getUsername())
                .role(user.getRole().name())
                .customerId(user.getCustomerId())
                .totpEnabled(user.isTotpEnabled())
                .build();
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.revoke(rawRefreshToken);
    }

    public UserResponse getProfile(User user) {
        return toResponse(userRepository.findById(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("User not found")));
    }

    @Transactional
    public TotpSetupResponse setupTotp(User user) {
        User managed = userRepository.findById(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        String secret = totpService.generateSecret();
        managed.setTotpSecret(secret);
        managed.setTotpEnabled(false);
        userRepository.save(managed);
        return TotpSetupResponse.builder()
                .secret(secret)
                .otpAuthUrl(totpService.buildOtpAuthUrl("BankingSystem", managed.getUsername(), secret))
                .build();
    }

    @Transactional
    public void enableTotp(User user, String code) {
        User managed = userRepository.findById(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (managed.getTotpSecret() == null) {
            throw new IllegalArgumentException("Set up the authenticator first");
        }
        if (!totpService.verifyCode(managed.getTotpSecret(), code)) {
            throw new IllegalArgumentException("Invalid authenticator code");
        }
        managed.setTotpEnabled(true);
        userRepository.save(managed);
        auditService.record(managed, "TOTP_ENABLED", "Two-factor authentication enabled");
    }

    @Transactional
    public void disableTotp(User user, String code) {
        User managed = userRepository.findById(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (!managed.isTotpEnabled()) {
            return;
        }
        if (!totpService.verifyCode(managed.getTotpSecret(), code)) {
            throw new IllegalArgumentException("Invalid authenticator code");
        }
        managed.setTotpEnabled(false);
        managed.setTotpSecret(null);
        userRepository.save(managed);
        auditService.record(managed, "TOTP_DISABLED", "Two-factor authentication disabled");
    }

    @Transactional
    public void changePassword(User user, ChangePasswordRequest request) {
        User managed = userRepository.findById(user.getId())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (!passwordEncoder.matches(request.getCurrentPassword(), managed.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }
        managed.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(managed);
        refreshTokenService.revokeAll(managed);
        auditService.record(managed, "PASSWORD_CHANGED", "Password changed, all sessions revoked");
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
        auditService.record(user, "SIGN_IN_ADDRESS_CHANGED", "Sign-in address changed after a reviewed details request");
    }

    private LoginResponse issueTokens(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        RefreshTokenService.IssuedToken refresh = refreshTokenService.issue(user);
        return LoginResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refresh.rawToken())
                .tokenType("Bearer")
                .expiresInMs(jwtService.getAccessTokenMs())
                .username(user.getUsername())
                .role(user.getRole().name())
                .customerId(user.getCustomerId())
                .totpEnabled(user.isTotpEnabled())
                .build();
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
