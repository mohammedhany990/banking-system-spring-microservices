package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

public class AccountLockedException extends ApiFailure {

    public AccountLockedException(String wait) {
        super(HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_LOCKED",
                "Too many wrong passwords. Sign-in to this account is paused for " + wait + ".");
    }
}
