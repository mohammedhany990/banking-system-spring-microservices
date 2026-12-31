package com.bankingsystem.loan.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class LoanDecisionRequest {

    @NotNull
    private Boolean approved;

    /** Optional for approval; required when the administrator rejects the application. */
    private String reason;
}
