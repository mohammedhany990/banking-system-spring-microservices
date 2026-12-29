package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;

import com.bankingsystem.transaction.entity.DepositSource;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TellerDepositRequest {

    @NotNull(message = "Account ID is required")
    private Long accountId;

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "0.01", message = "Amount must be greater than 0")
    @Digits(integer = 16, fraction = 2, message = "Invalid amount format")
    private BigDecimal amount;

    @NotNull(message = "The source of the money is required")
    private DepositSource source;

    @Size(max = 100, message = "A reference is at most 100 characters")
    private String reference;

    @Size(max = 250, message = "A narration is at most 250 characters")
    private String narration;
}
