package com.bankingsystem.transaction.dto;

import java.math.BigDecimal;
import java.util.List;

public record TreasurySnapshot(List<TreasuryPosition> accounts, BigDecimal customerLiability) {
}
