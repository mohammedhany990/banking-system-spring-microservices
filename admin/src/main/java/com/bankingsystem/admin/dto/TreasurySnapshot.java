package com.bankingsystem.admin.dto;

import java.math.BigDecimal;
import java.util.List;

public record TreasurySnapshot(List<TreasuryPosition> accounts, BigDecimal customerLiability) {
}
