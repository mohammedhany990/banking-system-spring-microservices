package com.bankingsystem.customer.entity;

/** The life of a cheque book request, from the customer asking to the bank handing it over. */
public enum ChequeBookStatus {
    SUBMITTED,
    APPROVED,
    ISSUED,
    REJECTED,
    CANCELLED
}
