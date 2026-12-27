package com.bankingsystem.customer.dto;

import java.time.Instant;

import com.bankingsystem.customer.entity.ChequeBookStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ChequeBookRequestDto {

    private Long id;
    private String reference;
    private Long accountId;
    private String accountNumber;
    private int leaves;
    private ChequeBookStatus status;
    private Instant submittedAt;
    private Instant decidedAt;
    private String decisionReason;
}
