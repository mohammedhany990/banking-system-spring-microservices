package com.bankingsystem.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UserStatusRequest(@NotNull Boolean active, @NotBlank String reason) {
}
