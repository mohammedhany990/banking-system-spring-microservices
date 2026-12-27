package com.bankingsystem.transaction.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class NotificationClientException extends ApiFailure {

    public NotificationClientException(String message) {
        super(HttpStatus.BAD_GATEWAY, "NOTIFICATION_UNAVAILABLE", message);
    }

    public NotificationClientException(String message, Throwable cause) {
        super(HttpStatus.BAD_GATEWAY, "NOTIFICATION_UNAVAILABLE", message, cause);
    }

}
