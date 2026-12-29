package com.bankingsystem.notification.service;

import java.util.HashMap;
import java.util.Map;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import com.bankingsystem.notification.config.NotificationConfig;
import com.bankingsystem.notification.dto.NotificationDto;
import com.bankingsystem.notification.dto.EmailVerificationEmailRequest;
import com.bankingsystem.notification.dto.PasswordResetEmailRequest;
import com.bankingsystem.notification.dto.TransferCodeEmailRequest;
import com.bankingsystem.notification.email.EmailLanguage;
import com.bankingsystem.notification.email.EmailMessage;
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
        Map<String, String> params = new HashMap<>();
        params.put(EmailMessage.CODE, request.getCode());
        NotificationDto notification = NotificationDto.builder()
                .customerId(request.getCustomerId())
                .customerEmail(request.getRecipientEmail())
                .title(EmailMessage.PASSWORD_RESET.title(EmailLanguage.EN, params))
                .message(request.getCode())
                .type(NotificationType.PASSWORD_RESET)
                .template(EmailMessage.PASSWORD_RESET.name())
                .params(params)
                .language(request.getLanguage())
                .build();
        sendNotification(notification);
    }

    public void sendEmailVerificationCode(EmailVerificationEmailRequest request) {
        Map<String, String> params = new HashMap<>();
        params.put(EmailMessage.CODE, request.getCode());
        NotificationDto notification = NotificationDto.builder()
                .customerId(request.getCustomerId())
                .customerEmail(request.getRecipientEmail())
                .title(EmailMessage.EMAIL_VERIFICATION.title(EmailLanguage.EN, params))
                .message(request.getCode())
                .type(NotificationType.EMAIL_VERIFICATION)
                .template(EmailMessage.EMAIL_VERIFICATION.name())
                .params(params)
                .language(request.getLanguage())
                .build();
        sendNotification(notification);
    }

    public void sendTransferCode(TransferCodeEmailRequest request) {
        Map<String, String> params = new HashMap<>();
        params.put(EmailMessage.CODE, request.getCode());
        params.put(EmailMessage.AMOUNT, request.getAmount());
        NotificationDto notification = NotificationDto.builder()
                .customerId(request.getCustomerId())
                .customerEmail(request.getRecipientEmail())
                .title(EmailMessage.TRANSFER_CODE.title(EmailLanguage.EN, params))
                .message(request.getCode())
                .type(NotificationType.TRANSFER_CODE)
                .template(EmailMessage.TRANSFER_CODE.name())
                .params(params)
                .language(request.getLanguage())
                .build();
        sendNotification(notification);
    }
}
