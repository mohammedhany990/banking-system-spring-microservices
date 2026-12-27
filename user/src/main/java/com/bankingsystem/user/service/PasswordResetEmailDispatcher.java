package com.bankingsystem.user.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import com.bankingsystem.contract.ServiceSecret;
import com.bankingsystem.user.client.PasswordResetNotificationClient;
import com.bankingsystem.user.dto.PasswordResetEmailRequest;

import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class PasswordResetEmailDispatcher {

    private final PasswordResetService passwordResetService;
    private final PasswordResetNotificationClient notificationClient;
    private final String notificationToken;

    public PasswordResetEmailDispatcher(
            PasswordResetService passwordResetService,
            PasswordResetNotificationClient notificationClient,
            @Value("${INTERNAL_NOTIFICATION_TOKEN:${PASSWORD_RESET_NOTIFICATION_TOKEN:}}") String notificationToken) {
        this.passwordResetService = passwordResetService;
        this.notificationClient = notificationClient;
        this.notificationToken = ServiceSecret.require("INTERNAL_NOTIFICATION_TOKEN", notificationToken, 32);
    }

    @Async("passwordResetExecutor")
    public void dispatchResetCodeForEmail(String email) {
        try {
            passwordResetService.createResetCodeForEmail(email).ifPresent(reset -> {
                try {
                    notificationClient.sendPasswordResetEmail(notificationToken,
                            new PasswordResetEmailRequest(reset.getEmail(), reset.getCode(), reset.getCustomerId()));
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
