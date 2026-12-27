package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import lombok.Data;

/** The transfer the customer wants a code for. */
@Data
public class TransferConfirmationRequest {

    @NotNull
    private Long fromAccountId;

    @NotNull
    private String toAccountNumber;

    @NotNull
    @DecimalMin(value = "0.01", message = "The amount must be greater than zero")
    private BigDecimal amount;

    private String description;
}
