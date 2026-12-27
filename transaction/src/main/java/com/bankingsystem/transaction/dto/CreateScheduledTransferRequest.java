package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import lombok.Data;

/** A transfer to date for later: where it goes, how much, and the day it should leave. */
@Data
public class CreateScheduledTransferRequest {

    @NotNull
    private Long fromAccountId;

    @NotNull
    private String toAccountNumber;

    @NotNull
    @DecimalMin(value = "0.01", message = "The amount must be greater than zero")
    private BigDecimal amount;

    private String description;

    @NotNull
    private LocalDate executeOn;
}
