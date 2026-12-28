package com.bankingsystem.notification.client;

import lombok.Data;

/** The part of the customer's record an email reads. Everything else on the record is ignored. */
@Data
public class CustomerProfile {

    private Long id;

    /** "ar" or "en"; the language the customer reads the bank in. */
    private String preferredLanguage;
}
