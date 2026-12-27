package com.bankingsystem.user.dto;

import com.bankingsystem.user.entity.Role;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RoleChangeRequest {

    @NotNull
    private Role role;

    private String reason;
}
