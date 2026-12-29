package com.bankingsystem.transaction.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TellerDepositReversalRequest {

    @NotBlank(message = "A reversal needs a reason")
    @Size(max = 250, message = "A reason is at most 250 characters")
    private String reason;
}
