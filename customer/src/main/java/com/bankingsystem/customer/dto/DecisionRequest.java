package com.bankingsystem.customer.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** The reason an administrator records when they decide a request. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DecisionRequest {

    @Size(max = 500, message = "A reason is at most 500 characters")
    private String reason;
}
