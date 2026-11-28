package com.bankingsystem.notification.service;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.bankingsystem.notification.dto.NotificationDto;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@AllArgsConstructor
@Slf4j
public class NotificationConsumer {

    private final NotificationDeliveryService deliveryService;

    @RabbitListener(queues = "${rabbitmq.queues.notification}")
    public void receiveNotification(NotificationDto notificationDto) {
        log.info("Received {} notification for customer {}",
                notificationDto.getType(), notificationDto.getCustomerId());
        deliveryService.sendNotification(notificationDto);
    }
}
