package com.bankingsystem.card.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.bankingsystem.card.entity.CardNetwork;
import com.bankingsystem.card.entity.CardStatus;
import com.bankingsystem.card.entity.CardType;
import com.bankingsystem.card.entity.LimitPeriod;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class CardDto {

    private Long id;
    private String cardNumber;
    private String cardHolderName;
    private LocalDate expiryDate;
    private CardNetwork cardNetwork;
    private CardType cardType;
    private CardStatus status;
    private Long accountId;
    private BigDecimal perTransactionLimit;
    private BigDecimal periodLimit;
    private LimitPeriod periodType;
    private boolean internationalEnabled;
    private boolean pinSet;
}
