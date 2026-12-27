package com.bankingsystem.user.dto;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** What the notification service needs to put a security message in the inbox and in the mail. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SecurityNotificationRequest {

    @NotNull
    private Long customerId;

    @NotBlank
    private String customerEmail;

    @NotBlank
    private String title;

    @NotBlank
    private String message;

    @NotBlank
    private String type;

    /** The bank's message this notice is, so the email is written the way that message reads. */
    private String template;

    /** The facts that message needs: the device, the location, the count. */
    private Map<String, String> params;
}
