package com.bankingsystem.admin.dto;

import java.util.List;

public record TellerWithdrawalPage(List<TellerWithdrawalView> content, int number, int size, long totalElements,
        int totalPages) {
}
