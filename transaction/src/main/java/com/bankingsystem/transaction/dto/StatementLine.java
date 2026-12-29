package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One row of a statement, as it is printed: the amount with its direction, the same amount
 * signed, and the balance the account held immediately after the row.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StatementLine {

    private LocalDateTime date;

    private String reference;

    private String type;

    private String status;

    /** IN for money that arrived, OUT for money that left, whichever type the row carries. */
    private String direction;

    private String description;

    /** The code and values the description is written from, when the row carries them. */
    private String descriptionCode;

    private String descriptionParam;

    private String descriptionParam2;

    private String source;

    private String sourceReference;

    private String operator;

    private Long relatedAccountId;

    private BigDecimal amount;

    private BigDecimal signedAmount;

    private BigDecimal balance;
}
