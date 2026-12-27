package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.bankingsystem.transaction.entity.StandingOrder;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateStandingOrderRequest {

    @NotNull
    private Long fromAccountId;

    private Long toAccountId;

    private String toAccountNumber;

    @NotNull
    @Positive
    private BigDecimal amount;

    private String description;

    @NotNull
    private StandingOrder.Frequency frequency;

    @NotNull
    private LocalDate firstExecutionDate;
}
