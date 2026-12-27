package com.bankingsystem.notification.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class InvalidNotificationException extends ApiFailure {
    public InvalidNotificationException(String message) {
        super(HttpStatus.BAD_REQUEST, "NOTIFICATION_INVALID", message);
    }
}
