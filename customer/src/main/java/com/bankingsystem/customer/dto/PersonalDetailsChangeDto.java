package com.bankingsystem.customer.dto;

import java.time.Instant;

import com.bankingsystem.customer.entity.ChangeStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PersonalDetailsChangeDto {

    private Long id;
    private String reference;
    private ChangeStatus status;
    private String currentEmail;
    private String currentPhone;
    private String currentAddress;
    private String requestedEmail;
    private String requestedPhone;
    private String requestedAddress;
    private Instant submittedAt;
    private Instant decidedAt;
    private String decisionReason;
}
