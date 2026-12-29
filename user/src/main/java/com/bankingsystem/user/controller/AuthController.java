package com.bankingsystem.user.controller;

import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.user.device.ClientDevice;
import com.bankingsystem.user.dto.ChangePasswordRequest;
import com.bankingsystem.user.dto.ForgotPasswordRequest;
import com.bankingsystem.user.dto.LoginRequest;
import com.bankingsystem.user.dto.LoginResponse;
import com.bankingsystem.user.dto.RefreshRequest;
import com.bankingsystem.user.dto.RegisterRequest;
import com.bankingsystem.user.dto.RegisterResponse;
import com.bankingsystem.user.dto.ResendVerificationRequest;
import com.bankingsystem.user.dto.VerifyEmailRequest;
import com.bankingsystem.user.dto.ResetPasswordRequest;
import com.bankingsystem.user.dto.TotpCodeRequest;
import com.bankingsystem.user.dto.TotpPasswordRequest;
import com.bankingsystem.user.dto.TotpSetupResponse;
import com.bankingsystem.user.dto.UserResponse;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.user.service.PasswordResetEmailDispatcher;
import com.bankingsystem.user.service.PasswordResetService;
import com.bankingsystem.user.service.UserService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final UserService userService;
    private final PasswordResetEmailDispatcher passwordResetEmailDispatcher;
    private final PasswordResetService passwordResetService;

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<RegisterResponse>> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.<RegisterResponse>builder()
                .success(true)
                .message("Account created; confirm your email address to sign in")
                .data(userService.register(request))
                .build());
    }

    @PostMapping("/verify-email")
    public ResponseEntity<ApiResponse<LoginResponse>> verifyEmail(@Valid @RequestBody VerifyEmailRequest request,
            HttpServletRequest servletRequest) {
        ClientDevice device = ClientDevice.from(servletRequest, request.getClientTimeZone());
        return ResponseEntity.ok(ApiResponse.<LoginResponse>builder()
                .success(true)
                .message("Email address confirmed")
                .data(userService.verifyEmail(request, device))
                .build());
    }

    @PostMapping("/verify-email/resend")
    public ResponseEntity<ApiResponse<RegisterResponse>> resendVerification(
            @Valid @RequestBody ResendVerificationRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.<RegisterResponse>builder()
                .success(true)
                .message("If that address is waiting for confirmation, a new code is on its way")
                .data(userService.resendVerification(request))
                .build());
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        try {
            passwordResetEmailDispatcher.dispatchResetCodeForEmail(request.getEmail());
        } catch (TaskRejectedException ex) {
            log.warn("Password reset request could not be queued");
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.<Void>builder()
                .success(true)
                .message("If an account with that email exists, a reset code has been sent.")
                .build());
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.resetPassword(request.getEmail(), request.getCode(), request.getNewPassword());
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Password reset successfully.")
                .build());
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request,
            HttpServletRequest servletRequest) {
        ClientDevice device = ClientDevice.from(servletRequest, request.getClientTimeZone());
        return ResponseEntity.ok(ApiResponse.<LoginResponse>builder()
                .success(true)
                .message("Login successful")
                .data(userService.login(request, device))
                .build());
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<LoginResponse>> refresh(@Valid @RequestBody RefreshRequest request) {
        return ResponseEntity.ok(ApiResponse.<LoginResponse>builder()
                .success(true)
                .message("Token refreshed")
                .data(userService.refresh(request.getRefreshToken()))
                .build());
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(@Valid @RequestBody RefreshRequest request) {
        userService.logout(request.getRefreshToken());
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Logged out")
                .build());
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> me(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(ApiResponse.<UserResponse>builder()
                .success(true)
                .message("Profile retrieved")
                .data(userService.getProfile(user))
                .build());
    }

    @PostMapping("/totp/setup")
    public ResponseEntity<ApiResponse<TotpSetupResponse>> setupTotp(@AuthenticationPrincipal User user,
            @Valid @RequestBody(required = false) TotpPasswordRequest request) {
        String password = request == null ? null : request.getPassword();
        return ResponseEntity.ok(ApiResponse.<TotpSetupResponse>builder()
                .success(true)
                .message("Authenticator setup created")
                .data(userService.setupTotp(user, password))
                .build());
    }

    @PostMapping("/totp/enable")
    public ResponseEntity<ApiResponse<Void>> enableTotp(@AuthenticationPrincipal User user,
            @Valid @RequestBody TotpCodeRequest request) {
        userService.enableTotp(user, request.getCode(), request.getPassword());
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Two-factor authentication enabled")
                .build());
    }

    @PostMapping("/totp/disable")
    public ResponseEntity<ApiResponse<Void>> disableTotp(@AuthenticationPrincipal User user,
            @Valid @RequestBody TotpCodeRequest request) {
        userService.disableTotp(user, request.getCode(), request.getPassword());
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Two-factor authentication disabled")
                .build());
    }

    @PostMapping("/change-password")
    public ResponseEntity<ApiResponse<Void>> changePassword(@AuthenticationPrincipal User user,
            @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(user, request);
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Password changed; other sessions were signed out")
                .build());
    }
}
