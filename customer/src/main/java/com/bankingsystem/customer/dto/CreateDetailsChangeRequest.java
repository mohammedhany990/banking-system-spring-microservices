package com.bankingsystem.customer.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** The values the customer wants instead. A field left empty means it stays as it is. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class CreateDetailsChangeRequest {

    @Email(message = "That is not a valid email address")
    @Size(max = 255, message = "An email is at most 255 characters")
    private String email;

    @Pattern(regexp = "^[0-9+() -]{6,40}$", message = "That is not a valid phone number")
    private String phone;

    @Size(max = 255, message = "An address is at most 255 characters")
    private String address;
}
