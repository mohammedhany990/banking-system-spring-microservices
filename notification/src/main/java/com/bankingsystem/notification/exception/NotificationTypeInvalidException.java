package com.bankingsystem.notification.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class NotificationTypeInvalidException extends ApiFailure {

    public NotificationTypeInvalidException(String message) {
        super(HttpStatus.BAD_REQUEST, "NOTIFICATION_TYPE_INVALID", message);
    }

    public NotificationTypeInvalidException(String message, Throwable cause) {
        super(HttpStatus.BAD_REQUEST, "NOTIFICATION_TYPE_INVALID", message, cause);
    }
}
