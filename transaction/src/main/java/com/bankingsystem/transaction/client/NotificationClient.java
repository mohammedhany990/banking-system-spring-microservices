package com.bankingsystem.transaction.client;



import com.bankingsystem.transaction.client.fallback.NotificationClientFallback;
import com.bankingsystem.transaction.dto.CreateNotificationDto;
import com.bankingsystem.transaction.dto.TransferCodeEmailDto;
import com.bankingsystem.contract.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "notification-service", fallback = NotificationClientFallback.class)
public interface NotificationClient {


    @PostMapping("/api/v1/notifications")
    ApiResponse<Void> createNotification(@RequestBody CreateNotificationDto dto);

    /** The one path a transfer code email takes, the same service every other notice uses. */
    @PostMapping("/api/v1/notifications/internal/transfer-code-email")
    void sendTransferCode(@RequestHeader("X-Internal-Notification-Token") String serviceToken,
            @RequestBody TransferCodeEmailDto dto);
}