package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;

/**
 * A customer's ceilings and what is left of them. A null ceiling or remainder means the customer
 * has not set that ceiling.
 */
public record TransferLimitResponse(
        boolean confirmTransfers,
        BigDecimal dailyLimit,
        BigDecimal monthlyLimit,
        BigDecimal sentToday,
        BigDecimal sentThisMonth,
        BigDecimal dailyRemaining,
        BigDecimal monthlyRemaining) {
}
