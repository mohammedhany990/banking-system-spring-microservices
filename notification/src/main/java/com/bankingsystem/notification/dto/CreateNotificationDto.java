package com.bankingsystem.notification.dto;

import java.util.Map;

import com.bankingsystem.notification.entity.NotificationType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateNotificationDto {

    @NotNull(message = "Customer ID must not be null")
    private Long customerId;

    @NotBlank(message = "Customer Email must not be blank")
    private String customerEmail;

    @NotBlank(message = "Title must not be blank")
    private String title;

    @NotBlank(message = "Message must not be blank")
    private String message;

    @NotNull(message = "Notification type must not be null")
    private String type;

    /** Why the payment failed, as the code a screen translates; absent on notices that cannot fail. */
    private String reasonCode;

    /**
     * Which of the bank's messages this is, named the way {@code EmailMessage} names them. When it
     * is missing the email carries the composed title and message as they are.
     */
    private String template;

    /** The facts the message needs to be written: the code, the amount, the device, the count. */
    private Map<String, String> params;

    /** "ar" or "en" when the sender knows it; otherwise the customer's record decides. */
    private String language;
}

