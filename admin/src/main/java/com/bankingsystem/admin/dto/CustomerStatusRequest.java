package com.bankingsystem.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CustomerStatusRequest(@NotNull String status, @NotBlank String reason) {
}
