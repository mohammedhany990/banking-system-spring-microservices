package com.bankingsystem.user.dto;

import com.bankingsystem.user.entity.Role;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserResponse {

    private Long id;
    private String fullName;
    private String username;
    private String email;
    private Role role;
    private Long customerId;
    private boolean active;
    private boolean totpEnabled;
}
