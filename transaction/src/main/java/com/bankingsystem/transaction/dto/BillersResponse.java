package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * The biller catalogue as the screens receive it: codes to translate, and the ceiling the
 * screen checks the typed amount against before it asks the server to charge anything.
 */
public record BillersResponse(List<String> billers, BigDecimal maxAmount) {
}
