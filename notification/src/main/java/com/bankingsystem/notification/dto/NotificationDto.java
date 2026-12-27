package com.bankingsystem.notification.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import com.bankingsystem.notification.entity.NotificationType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationDto {

    private UUID id;
    private Long customerId;
    private String customerEmail;
    private String title;
    private String message;
    private NotificationType type;
    private String reasonCode;
    private boolean read;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
