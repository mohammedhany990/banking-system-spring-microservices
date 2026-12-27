package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class NetworkThrottledException extends ApiFailure {

    public NetworkThrottledException(String wait) {
        super(HttpStatus.TOO_MANY_REQUESTS, "NETWORK_THROTTLED",
                "Too many wrong passwords from this network. Sign-in is paused for " + wait + ".");
    }
}
