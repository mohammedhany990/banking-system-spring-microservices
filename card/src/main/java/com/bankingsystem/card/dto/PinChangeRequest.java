package com.bankingsystem.card.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PinChangeRequest {

    /** Empty only while the card has no PIN yet, which is how a card is issued. */
    private String currentPin;

    @NotBlank(message = "A new PIN is required")
    @Pattern(regexp = "\\d{4,6}", message = "A PIN is 4 to 6 digits")
    private String newPin;
}
