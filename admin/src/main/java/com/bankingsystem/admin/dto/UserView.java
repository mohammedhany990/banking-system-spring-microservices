package com.bankingsystem.admin.dto;

public record UserView(Long id, String fullName, String username, String email, String role, Long customerId,
        boolean active, boolean totpEnabled) {
}
