package com.bankingsystem.user.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import com.bankingsystem.user.dto.EmailVerificationEmailRequest;

@FeignClient(name = "notification-service", contextId = "emailVerificationNotificationClient")
public interface EmailVerificationNotificationClient {

    @PostMapping("/api/v1/notifications/internal/email-verification-email")
    void sendVerificationCode(
            @RequestHeader("X-Internal-Notification-Token") String serviceToken,
            @RequestBody EmailVerificationEmailRequest request);
}
