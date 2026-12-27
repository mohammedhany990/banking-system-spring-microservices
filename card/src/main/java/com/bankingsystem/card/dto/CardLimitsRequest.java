package com.bankingsystem.card.dto;

import java.math.BigDecimal;

import com.bankingsystem.card.entity.LimitPeriod;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A limit left empty means the card has no limit of that kind. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class CardLimitsRequest {

    @DecimalMin(value = "1.00", message = "A per-transaction limit must be at least 1.00")
    @Digits(integer = 16, fraction = 2, message = "Invalid per-transaction limit")
    private BigDecimal perTransactionLimit;

    @DecimalMin(value = "1.00", message = "A period limit must be at least 1.00")
    @Digits(integer = 16, fraction = 2, message = "Invalid period limit")
    private BigDecimal periodLimit;

    private LimitPeriod periodType;
}
