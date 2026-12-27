package com.bankingsystem.transaction.client.fallback;


import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.CreateNotificationDto;
import com.bankingsystem.transaction.dto.TransferCodeEmailDto;
import com.bankingsystem.contract.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class NotificationClientFallback implements NotificationClient {

    @Override
    public void sendTransferCode(String serviceToken, TransferCodeEmailDto dto) {
        throw new IllegalStateException("The notification service is unavailable, so the code was not sent");
    }

    @Override
    public ApiResponse<Void> createNotification(CreateNotificationDto dto) {
        log.error("Notification service is unavailable. Fallback triggered.");
        return ApiResponse.<Void>builder()
                .success(false)
                .message("Notification service is currently unavailable")
                .build();
    }
}