package com.bankingsystem.notification.dto;

import java.time.LocalDateTime;
import java.util.Map;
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

    /** Which entry of the bank's messages this is, so the email reads the way that message reads. */
    private String template;

    /** The few facts the message needs: the code, the amount, the device. */
    private Map<String, String> params;

    /** The language the sender already knew, or null to read it from the customer's record. */
    private String language;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
