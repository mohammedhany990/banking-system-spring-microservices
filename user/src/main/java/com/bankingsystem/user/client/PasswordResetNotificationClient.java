package com.bankingsystem.user.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import com.bankingsystem.user.dto.PasswordResetEmailRequest;

@FeignClient(name = "notification-service")
public interface PasswordResetNotificationClient {

    @PostMapping("/api/v1/notifications/internal/password-reset-email")
    void sendPasswordResetEmail(
            @RequestHeader("X-Password-Reset-Notification-Token") String serviceToken,
            @RequestBody PasswordResetEmailRequest request);
}
