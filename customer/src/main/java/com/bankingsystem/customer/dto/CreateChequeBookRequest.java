package com.bankingsystem.customer.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class CreateChequeBookRequest {

    @NotNull(message = "Choose the account the cheque book is for")
    private Long accountId;

    @Min(value = 25, message = "A cheque book has at least 25 leaves")
    @Max(value = 100, message = "A cheque book has at most 100 leaves")
    private int leaves;
}
