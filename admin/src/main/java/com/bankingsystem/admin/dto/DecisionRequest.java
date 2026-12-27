package com.bankingsystem.admin.dto;

import jakarta.validation.constraints.NotNull;

/**
 * A decision on an account opening or a loan.
 *
 * The reason is optional here and required where it matters: an account opening is refused without
 * one, because the customer is told why, while a loan decision does not need one.
 */
public record DecisionRequest(@NotNull Boolean approved, String reason) {
}
