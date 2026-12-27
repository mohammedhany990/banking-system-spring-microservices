package com.bankingsystem.card.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A payment asking the card for money, as a payment network would send it. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class AuthorisationRequest {

    @NotNull(message = "An amount is required")
    @DecimalMin(value = "0.01", message = "The amount must be greater than zero")
    @Digits(integer = 16, fraction = 2, message = "Invalid amount format")
    private BigDecimal amount;

    @NotBlank(message = "A currency is required")
    @Pattern(regexp = "[A-Za-z]{3}", message = "A currency is a three-letter code")
    private String currency;

    @NotBlank(message = "A merchant is required")
    @Size(max = 120, message = "A merchant name is at most 120 characters")
    private String merchant;
}
