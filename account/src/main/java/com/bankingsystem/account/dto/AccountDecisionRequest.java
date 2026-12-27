package com.bankingsystem.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AccountDecisionRequest {

    @NotNull
    private Boolean approved;

    @NotBlank(message = "A reason is required for the decision")
    private String reason;
}
