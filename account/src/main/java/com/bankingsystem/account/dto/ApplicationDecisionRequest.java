package com.bankingsystem.account.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApplicationDecisionRequest {

    @NotNull(message = "A decision is required")
    private Boolean approved;

    @Size(max = 500, message = "The reason is too long")
    private String reason;
}
