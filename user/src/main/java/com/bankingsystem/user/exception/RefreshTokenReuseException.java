package com.bankingsystem.user.exception;

import org.springframework.http.HttpStatus;

import com.bankingsystem.contract.ApiFailure;

/**
 * A refresh token that had already been rotated was presented again. Either it leaked or a
 * client is replaying it, so every session that belongs to that account ends here.
 */
public class RefreshTokenReuseException extends ApiFailure {

    public RefreshTokenReuseException() {
        super(HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_REUSED",
                "This session was already replaced. All sessions have been signed out.");
    }
}
