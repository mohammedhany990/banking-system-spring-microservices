package com.bankingsystem.notification.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** The code that confirms a new account's address, and where to send it. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class EmailVerificationEmailRequest {

    @NotBlank
    @Email
    private String recipientEmail;

    @NotBlank
    @Pattern(regexp = "\\d{6}")
    private String code;

    private Long customerId;

    private String language;
}
