package com.bankingsystem.admin.dto;

import java.util.List;

public record TellerPage(List<TellerDepositView> content, int number, int size, long totalElements,
        int totalPages) {
}
