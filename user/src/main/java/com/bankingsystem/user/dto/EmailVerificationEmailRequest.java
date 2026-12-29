package com.bankingsystem.user.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class EmailVerificationEmailRequest {

    private String recipientEmail;
    private String code;
    private Long customerId;
    private String language;
}
