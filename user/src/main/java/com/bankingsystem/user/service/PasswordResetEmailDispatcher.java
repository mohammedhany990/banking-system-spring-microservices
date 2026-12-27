package com.bankingsystem.user.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.bankingsystem.user.client.PasswordResetNotificationClient;
import com.bankingsystem.user.dto.PasswordResetEmailRequest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class PasswordResetEmailDispatcher {

    private final PasswordResetService passwordResetService;
    private final PasswordResetNotificationClient notificationClient;

    @Value("${PASSWORD_RESET_NOTIFICATION_TOKEN:}")
    private String notificationToken;

    @Async("passwordResetExecutor")
    public void dispatchResetCodeForEmail(String email) {
        try {
            passwordResetService.createResetCodeForEmail(email).ifPresent(reset -> {
                try {
                    if (!StringUtils.hasText(notificationToken)) {
                        throw new IllegalStateException("Password reset notification token is not configured");
                    }
                    notificationClient.sendPasswordResetEmail(notificationToken,
                            new PasswordResetEmailRequest(reset.getEmail(), reset.getCode()));
                } catch (RuntimeException ex) {
                    passwordResetService.discardUnsentResetCode(reset.getUserId(), reset.getOtpHash());
                    log.warn("Password reset email could not be queued");
                }
            });
        } catch (RuntimeException ex) {
            log.warn("Password reset request could not be processed");
        }
    }
}
