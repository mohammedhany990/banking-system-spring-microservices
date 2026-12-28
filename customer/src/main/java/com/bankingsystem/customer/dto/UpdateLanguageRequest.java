package com.bankingsystem.customer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Which of the bank's two languages this customer reads it in. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdateLanguageRequest {

    @NotBlank(message = "A language is required")
    @Pattern(regexp = "ar|en", message = "The bank writes in Arabic or English")
    private String language;
}
