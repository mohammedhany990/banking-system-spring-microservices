package com.bankingsystem.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TotpCodeRequest {

    @NotBlank(message = "Code is required")
    private String code;

    /** The current password, checked before the code; a call without one is refused by name. */
    @Size(max = 200, message = "Password is too long")
    private String password;
}
