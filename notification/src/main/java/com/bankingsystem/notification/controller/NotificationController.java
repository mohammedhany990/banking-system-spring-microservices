package com.bankingsystem.notification.controller;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import com.bankingsystem.notification.service.NotificationDeliveryService;
import com.bankingsystem.notification.service.NotificationPublisher;
import com.bankingsystem.notification.service.NotificationService;
import com.bankingsystem.notification.dto.CreateNotificationDto;
import com.bankingsystem.notification.dto.NotificationDto;
import com.bankingsystem.notification.dto.EmailVerificationEmailRequest;
import com.bankingsystem.notification.dto.PasswordResetEmailRequest;
import com.bankingsystem.notification.dto.TransferCodeEmailRequest;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.ServiceSecret;
import com.bankingsystem.notification.helper.CallerIdentity;
import com.bankingsystem.security.InternalCall;
import com.bankingsystem.security.InternalCallToken;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationPublisher notificationPublisher;
    private final NotificationDeliveryService notificationDeliveryService;
    private final String notificationToken;
    private final InternalCallToken internalCallToken;

    public NotificationController(
            NotificationService notificationService,
            NotificationPublisher notificationPublisher,
            NotificationDeliveryService notificationDeliveryService,
            @Value("${INTERNAL_NOTIFICATION_TOKEN:${PASSWORD_RESET_NOTIFICATION_TOKEN:}}") String notificationToken,
            InternalCallToken internalCallToken) {
        this.notificationService = notificationService;
        this.notificationPublisher = notificationPublisher;
        this.notificationDeliveryService = notificationDeliveryService;
        this.notificationToken = ServiceSecret.require("INTERNAL_NOTIFICATION_TOKEN", notificationToken, 32);
        this.internalCallToken = internalCallToken;
    }

    /**
     * The bank's own services raise notifications for a customer; a customer may only raise one
     * for themselves. Anything else is refused, so this endpoint cannot be used to put words in
     * front of another customer.
     */
    @PostMapping
    public ResponseEntity<ApiResponse<Void>> createNotification(
            @RequestHeader(value = InternalCall.HEADER, required = false) String serviceToken,
            @Valid @RequestBody CreateNotificationDto dto) {
        if (!internalCallToken.matches(serviceToken)) {
            Long caller = CallerIdentity.customerId();
            if (caller == null || !caller.equals(dto.getCustomerId())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
            }
        }
        notificationService.createNotification(dto);
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .success(true)
                .message("Notification created successfully")
                .build();
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }


    @PostMapping("/internal/password-reset-email")
    public ResponseEntity<Void> sendPasswordResetEmail(
            @RequestHeader(value = "X-Password-Reset-Notification-Token", required = false) String suppliedToken,
            @Valid @RequestBody PasswordResetEmailRequest request) {
        if (!StringUtils.hasText(suppliedToken)
                || !MessageDigest.isEqual(notificationToken.getBytes(StandardCharsets.UTF_8),
                        suppliedToken.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!notificationDeliveryService.isEmailEnabled()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        notificationPublisher.sendPasswordResetEmail(request);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/internal/transfer-code-email")
    public ResponseEntity<Void> sendTransferCode(
            @RequestHeader(value = "X-Internal-Notification-Token", required = false) String suppliedToken,
            @Valid @RequestBody TransferCodeEmailRequest request) {
        if (!StringUtils.hasText(suppliedToken)
                || !MessageDigest.isEqual(notificationToken.getBytes(StandardCharsets.UTF_8),
                        suppliedToken.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!notificationDeliveryService.isEmailEnabled()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        notificationPublisher.sendTransferCode(request);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/internal/email-verification-email")
    public ResponseEntity<Void> sendEmailVerificationCode(
            @RequestHeader(value = "X-Internal-Notification-Token", required = false) String suppliedToken,
            @Valid @RequestBody EmailVerificationEmailRequest request) {
        if (!StringUtils.hasText(suppliedToken)
                || !MessageDigest.isEqual(notificationToken.getBytes(StandardCharsets.UTF_8),
                        suppliedToken.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!notificationDeliveryService.isEmailEnabled()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        notificationPublisher.sendEmailVerificationCode(request);
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/inbox")
    public ResponseEntity<ApiResponse<List<NotificationDto>>> inbox() {
        return ResponseEntity.ok(ApiResponse.<List<NotificationDto>>builder()
                .success(true)
                .message("Notifications fetched successfully")
                .data(notificationService.inbox())
                .build());
    }

    @GetMapping("/inbox/unread-count")
    public ResponseEntity<ApiResponse<Long>> unreadCount() {
        return ResponseEntity.ok(ApiResponse.<Long>builder()
                .success(true)
                .message("Unread notifications counted")
                .data(notificationService.unreadCount())
                .build());
    }

    @PutMapping("/inbox/read-all")
    public ResponseEntity<ApiResponse<Integer>> markAllRead() {
        return ResponseEntity.ok(ApiResponse.<Integer>builder()
                .success(true)
                .message("Notifications marked as read")
                .data(notificationService.markAllRead())
                .build());
    }

    @GetMapping("/customer/{customerId}")
    public ResponseEntity<ApiResponse<List<NotificationDto>>> getNotificationsByCustomerId(
            @PathVariable Long customerId) {
        List<NotificationDto> notifications = notificationService.getNotificationsByCustomerId(customerId);
        ApiResponse<List<NotificationDto>> response = ApiResponse.<List<NotificationDto>>builder()
                .success(true)
                .message("Notifications fetched successfully")
                .data(notifications)
                .build();
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{notificationId}/read")
    public ResponseEntity<ApiResponse<NotificationDto>> markAsRead(
            @PathVariable UUID notificationId,
            @RequestParam boolean isRead) {
        NotificationDto updatedNotification = notificationService.markAsRead(notificationId, isRead);
        ApiResponse<NotificationDto> response = ApiResponse.<NotificationDto>builder()
                .success(true)
                .message("Notification status updated successfully")
                .data(updatedNotification)
                .build();
        return ResponseEntity.ok(response);
    }

}
