package com.bankingsystem.transaction.exception;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

/**
 * The bill is above the most a single bill may cost. It is refused before a row is written and
 * before any money moves, so a mistyped amount cannot leave the account short.
 */
public class BillAmountAboveLimitException extends ApiFailure {

    public BillAmountAboveLimitException(BigDecimal limit) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "BILL_AMOUNT_ABOVE_LIMIT",
                "A single bill can be at most " + limit + " EGP");
    }
}
