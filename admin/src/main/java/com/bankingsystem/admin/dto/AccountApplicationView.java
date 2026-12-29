package com.bankingsystem.admin.dto;

import java.time.Instant;
import java.time.LocalDate;

public record AccountApplicationView(Long id, Long customerId, String fullName, String nationalId,
        LocalDate dateOfBirth, String address, String city, String contactPhone, String contactEmail,
        String accountType, String status, Instant submittedAt, Instant reviewStartedAt, String reviewedBy,
        Instant decidedAt, String decisionReason, Long accountId, String accountNumber) {
}
