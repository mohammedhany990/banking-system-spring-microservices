package com.bankingsystem.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record DecisionRequest(@NotNull Boolean approved, @NotBlank String reason) {
}
