package com.bankingsystem.user.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The current password a person confirms with before they change two-step sign-in. It is not
 * marked required here: a call that leaves it out is refused by name, not by the bean validator,
 * so the screen can say what is missing.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TotpPasswordRequest {

    @Size(max = 200, message = "Password is too long")
    private String password;
}
