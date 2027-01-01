package com.bankingsystem.loan.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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

    @Size(max = 500)
    private String reason;
}
