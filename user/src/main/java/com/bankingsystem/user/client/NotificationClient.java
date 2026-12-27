package com.bankingsystem.user.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.user.dto.SecurityNotificationRequest;

@FeignClient(name = "notification-service", contextId = "securityNoticeClient")
public interface NotificationClient {

    @PostMapping("/api/v1/notifications")
    ApiResponse<Void> createNotification(@RequestBody SecurityNotificationRequest notification);
}
