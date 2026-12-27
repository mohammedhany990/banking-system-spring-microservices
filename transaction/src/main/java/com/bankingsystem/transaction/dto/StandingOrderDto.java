package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.bankingsystem.transaction.entity.StandingOrder;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StandingOrderDto {

    private Long id;
    private Long customerId;
    private Long fromAccountId;
    private Long toAccountId;
    private String toAccountNumber;
    private String toAccountName;
    private BigDecimal amount;
    private String description;
    private StandingOrder.Frequency frequency;
    private LocalDate nextExecutionDate;
    private Integer scheduledDay;
    private LocalDate lastExecutedDate;
    private boolean active;
    private int failureCount;
    private String lastFailureReason;
    private Instant lastFailureAt;
}
