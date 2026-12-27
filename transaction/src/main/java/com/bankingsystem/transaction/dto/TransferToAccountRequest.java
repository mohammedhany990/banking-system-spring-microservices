package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A transfer to an account number rather than to one of the caller's own accounts. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransferToAccountRequest {

    @NotNull
    private Long fromAccountId;

    @NotBlank
    private String toAccountNumber;

    @NotNull
    @Positive
    private BigDecimal amount;

    private String description;
}
