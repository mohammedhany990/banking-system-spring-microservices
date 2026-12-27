package com.bankingsystem.notification.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** The code a customer has to type before a transfer goes out, and where to send it. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransferCodeEmailRequest {

    @NotBlank
    @Email
    private String recipientEmail;

    @NotBlank
    @Pattern(regexp = "\\d{6}")
    private String code;

    @NotBlank
    private String amount;

    /** Whose transfer this is, so the email can be written in that customer's language. */
    private Long customerId;

    /** "ar" or "en" when the sender already knows; otherwise the customer's record decides. */
    private String language;
}
