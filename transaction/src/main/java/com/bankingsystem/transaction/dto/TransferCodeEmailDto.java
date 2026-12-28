package com.bankingsystem.transaction.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** What the notification service needs to email a transfer code. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransferCodeEmailDto {

    private String recipientEmail;

    private String code;

    private String amount;

    /** Whose transfer this is, so the email is written in that customer's language. */
    private Long customerId;
}
