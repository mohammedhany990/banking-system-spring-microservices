package com.bankingsystem.transaction.exception;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

/**
 * The transfer would take the customer past a ceiling they set themselves. Each ceiling has its
 * own code, so a screen can say which one was hit without reading the English message.
 */
public class TransferLimitExceededException extends ApiFailure {

    public enum Period {
        DAILY,
        MONTHLY
    }

    public TransferLimitExceededException(Period period, BigDecimal limit, BigDecimal alreadySent) {
        super(HttpStatus.UNPROCESSABLE_ENTITY,
                period == Period.DAILY ? "TRANSFER_DAILY_LIMIT_EXCEEDED" : "TRANSFER_MONTHLY_LIMIT_EXCEEDED",
                period == Period.DAILY
                        ? "This transfer is over your daily limit of " + limit + " EGP; " + alreadySent
                                + " EGP was already sent today"
                        : "This transfer is over your monthly limit of " + limit + " EGP; " + alreadySent
                                + " EGP was already sent this month");
    }
}
