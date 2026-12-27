package com.bankingsystem.card.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.bankingsystem.card.entity.AuthorisationOutcome;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class CardAuthorisationDto {

    private Long id;
    private String merchant;
    private BigDecimal amount;
    private String currency;
    private BigDecimal exchangeRate;
    private BigDecimal amountInEgp;
    private AuthorisationOutcome outcome;
    private String declineCode;
    private String reference;
    private Instant occurredAt;
}
