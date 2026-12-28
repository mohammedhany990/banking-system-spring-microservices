package com.bankingsystem.notification.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bankingsystem.notification.dto.CreateNotificationDto;
import com.bankingsystem.notification.dto.NotificationDto;
import com.bankingsystem.notification.entity.Notification;
import com.bankingsystem.notification.entity.NotificationType;
import com.bankingsystem.notification.exception.InvalidNotificationException;
import com.bankingsystem.notification.exception.NotificationTypeInvalidException;
import com.bankingsystem.notification.helper.CallerIdentity;
import com.bankingsystem.notification.helper.NotificationMapper;
import com.bankingsystem.notification.repository.NotificationRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationMapper notificationMapper;
    private final NotificationPublisher notificationPublisher;

    public NotificationDto createNotification(CreateNotificationDto dto) {
        Notification notification = notificationMapper.toEntity(dto);

        if (notification == null) {
            throw new InvalidNotificationException("Notification data could not be mapped from DTO.");
        }

        notification.setType(parseType(dto.getType()));

        validateNotification(notification);

        notification.setRead(false);

        Notification savedNotification = notificationRepository.save(notification);

        NotificationDto notificationDto = notificationMapper.toDto(savedNotification);
        // The stored notification is the customer's inbox entry; what the email needs to know
        // travels with it to the queue and is not kept on the row.
        notificationDto.setTemplate(dto.getTemplate());
        notificationDto.setParams(dto.getParams() == null ? java.util.Map.of() : dto.getParams());
        notificationDto.setLanguage(dto.getLanguage());

        notificationPublisher.sendNotification(notificationDto);

        return notificationDto;
    }

    private NotificationType parseType(String type) {
        if (!StringUtils.hasText(type)) {
            throw new NotificationTypeInvalidException("A notification must name its type");
        }
        try {
            return NotificationType.valueOf(type.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            log.warn("Invalid notification type: {}", type);
            throw new NotificationTypeInvalidException("That is not a notification type this service knows", e);
        }
    }

    private void validateNotification(Notification notification) {
        if (notification.getCustomerId() == null) {
            throw new InvalidNotificationException("Customer ID must not be null");
        }
        if (!StringUtils.hasText(notification.getTitle())) {
            throw new InvalidNotificationException("Notification title must not be null or empty");
        }
        if (!StringUtils.hasText(notification.getMessage())) {
            throw new InvalidNotificationException("Notification message must not be null or empty");
        }
        if (notification.getType() == null) {
            throw new InvalidNotificationException("Notification type must not be null");
        }
    }

    public List<NotificationDto> getNotificationsByCustomerId(Long customerId) {
        if (customerId == null) {
            throw new InvalidNotificationException("Customer ID must not be null");
        }

        CallerIdentity.requireOwner(customerId);
        List<Notification> notifications = notificationRepository.findByCustomerIdOrderByCreatedAtDesc(customerId);
        return notificationMapper.toDtoList(notifications);
    }

    /** The caller's own inbox, newest first. */
    public List<NotificationDto> inbox() {
        Long customerId = CallerIdentity.requireCustomerId();
        return notificationMapper.toDtoList(
                notificationRepository.findByCustomerIdOrderByCreatedAtDesc(customerId));
    }

    /** How many of the caller's notifications are still unread. */
    public long unreadCount() {
        return notificationRepository.countByCustomerIdAndReadFalse(CallerIdentity.requireCustomerId());
    }

    /** Marks everything the caller has not read yet, and says how many that was. */
    @org.springframework.transaction.annotation.Transactional
    public int markAllRead() {
        return notificationRepository.markAllRead(CallerIdentity.requireCustomerId(), LocalDateTime.now());
    }

    public NotificationDto markAsRead(UUID notificationId, boolean isRead) {
        if (notificationId == null) {
            throw new InvalidNotificationException("Notification ID must not be null");
        }

        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new InvalidNotificationException("Notification not found"));
        CallerIdentity.requireOwner(notification.getCustomerId());

        notification.setRead(isRead);
        Notification updatedNotification = notificationRepository.save(notification);
        return notificationMapper.toDto(updatedNotification);
    }
}
