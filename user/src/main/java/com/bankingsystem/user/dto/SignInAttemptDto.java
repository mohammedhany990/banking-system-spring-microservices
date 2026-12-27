package com.bankingsystem.user.dto;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SignInAttemptDto {

    private Long id;
    private Instant attemptedAt;
    private String deviceLabel;
    private String ipAddress;
    private boolean succeeded;
    private String failureCode;
}
