package com.bankingsystem.customer.entity;

/**
 * FROZEN: the customer can still sign in and read their accounts, but money cannot move.
 * SUSPENDED: the customer cannot sign in, and money cannot move.
 */
public enum CustomerStatus {
    ACTIVE,
    FROZEN,
    SUSPENDED
}
