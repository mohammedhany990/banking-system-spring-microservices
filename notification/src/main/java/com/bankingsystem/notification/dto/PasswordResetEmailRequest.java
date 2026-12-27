package com.bankingsystem.notification.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PasswordResetEmailRequest {

    @NotBlank
    @Email
    private String recipientEmail;

    @NotBlank
    @Pattern(regexp = "\\d{6}")
    private String code;
}
