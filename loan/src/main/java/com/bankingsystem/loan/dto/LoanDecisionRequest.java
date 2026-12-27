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

    /** Optional: a loan decision on an existing relationship does not need a paragraph. */
    private String reason;
}
