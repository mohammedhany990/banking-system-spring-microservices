package com.bankingsystem.notification.service;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import com.bankingsystem.notification.config.NotificationConfig;
import com.bankingsystem.notification.dto.NotificationDto;
import com.bankingsystem.notification.dto.PasswordResetEmailRequest;
import com.bankingsystem.notification.dto.TransferCodeEmailRequest;
import com.bankingsystem.notification.entity.NotificationType;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class NotificationPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final NotificationConfig notificationConfig;

    
    public void sendNotification(NotificationDto notificationDto) {
        rabbitTemplate.convertAndSend(
                notificationConfig.getInternalExchange(),
                notificationConfig.getInternalNotificationRoutingKey(),
                notificationDto);
    }

    public void sendPasswordResetEmail(PasswordResetEmailRequest request) {
        NotificationDto notification = NotificationDto.builder()
                .customerEmail(request.getRecipientEmail())
                .title("Reset your Hany Bank password")
                .message(request.getCode())
                .type(NotificationType.PASSWORD_RESET)
                .build();
        sendNotification(notification);
    }

    public void sendTransferCode(TransferCodeEmailRequest request) {
        NotificationDto notification = NotificationDto.builder()
                .customerEmail(request.getRecipientEmail())
                .title("Confirm your transfer of " + request.getAmount())
                .message(request.getCode())
                .type(NotificationType.TRANSFER_CODE)
                .build();
        sendNotification(notification);
    }
}
