package com.bankingsystem.card.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class TransactionClientException  extends ApiFailure{
public TransactionClientException(String message) {
    super(HttpStatus.BAD_GATEWAY, "TRANSACTION_UNAVAILABLE", message);
}
}
