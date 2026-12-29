package com.bankingsystem.user.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RegisterResponse {

    private String email;
    private Long customerId;
    private boolean verificationRequired;
    private boolean codeSent;
    private long codeExpiresInSeconds;
    private long resendAfterSeconds;
}
