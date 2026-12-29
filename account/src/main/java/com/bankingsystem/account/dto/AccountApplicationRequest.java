package com.bankingsystem.account.dto;

import java.time.LocalDate;

import com.bankingsystem.account.entity.AccountType;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AccountApplicationRequest {

    @NotBlank(message = "Full name is required")
    @Size(max = 160, message = "Full name is too long")
    private String fullName;

    @NotBlank(message = "National ID is required")
    @Pattern(regexp = "\\d{14}", message = "A national ID is 14 digits")
    private String nationalId;

    @NotNull(message = "Date of birth is required")
    private LocalDate dateOfBirth;

    @NotBlank(message = "Address is required")
    @Size(max = 300, message = "Address is too long")
    private String address;

    @Size(max = 120, message = "City is too long")
    private String city;

    @NotBlank(message = "A phone number is required")
    @Size(max = 40, message = "Phone number is too long")
    private String contactPhone;

    @Email(message = "That is not an email address")
    @Size(max = 160, message = "Email is too long")
    private String contactEmail;

    @NotNull(message = "Account type is required")
    private AccountType accountType;
}
