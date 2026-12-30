package com.bankingsystem.notification.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class InboxNotYoursException extends ApiFailure {
    public InboxNotYoursException() {
        super(HttpStatus.FORBIDDEN, "FORBIDDEN", "That notification belongs to someone else");
    }
}
