package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;

import lombok.Data;

/** What a customer sends to set their own ceilings. A null ceiling clears that one. */
@Data
public class UpdateTransferLimitsRequest {

    @DecimalMin(value = "0.01", message = "The daily limit must be greater than zero")
    private BigDecimal dailyLimit;

    @DecimalMin(value = "0.01", message = "The monthly limit must be greater than zero")
    private BigDecimal monthlyLimit;

    /**
     * Whether every transfer should need a code emailed to the customer first. Left out means the
     * customer said nothing about it, so the stored answer stands: a client that only changes a
     * ceiling must not switch the code off on the way past.
     */
    private Boolean confirmTransfers;
}
