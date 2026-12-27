package com.bankingsystem.customer.exception;

import com.bankingsystem.contract.ApiFailure;
import org.springframework.http.HttpStatus;

public class DetailsChangeRequiresReviewException extends ApiFailure {

    public DetailsChangeRequiresReviewException() {
        super(HttpStatus.FORBIDDEN, "DETAILS_CHANGE_REQUIRES_REVIEW",
                "Email, phone, address and username changes go through a request the bank reviews");
    }
}
