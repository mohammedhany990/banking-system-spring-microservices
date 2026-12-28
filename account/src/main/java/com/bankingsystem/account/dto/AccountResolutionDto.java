package com.bankingsystem.account.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * What a payer needs to check before sending money, and nothing more: enough of the holder's
 * name to recognise them, the last four digits of the account, and whether it can take money.
 * The full number, the IBAN and the holder's identity stay inside the bank.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AccountResolutionDto {

    private String maskedName;

    private String lastFour;

    private boolean active;
}
