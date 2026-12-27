package com.bankingsystem.admin.dto;

public record CustomerView(Long id, String firstName, String lastName, String username, String email,
        String phone, String address, boolean active, String status, String statusReason) {
}
