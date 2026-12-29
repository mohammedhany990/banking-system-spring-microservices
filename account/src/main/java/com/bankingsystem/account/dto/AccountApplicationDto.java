package com.bankingsystem.account.dto;

import java.time.Instant;
import java.time.LocalDate;

import com.bankingsystem.account.entity.AccountType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AccountApplicationDto {

    private Long id;

    private Long customerId;

    private String fullName;

    private String nationalId;

    private LocalDate dateOfBirth;

    private String address;

    private String city;

    private String contactPhone;

    private String contactEmail;

    private AccountType accountType;

    private String status;

    private Instant submittedAt;

    private Instant reviewStartedAt;

    private String reviewedBy;

    private Instant decidedAt;

    private String decisionReason;

    private Long accountId;

    private String accountNumber;
}
