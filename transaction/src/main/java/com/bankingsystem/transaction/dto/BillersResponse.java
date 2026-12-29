package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * The biller catalogue as the screens receive it: each biller's code and the bank's name for it in
 * each language, and the ceiling the screen checks the typed amount against before it asks the
 * server to charge anything.
 */
public record BillersResponse(List<BillerView> billers, BigDecimal maxAmount) {
}
