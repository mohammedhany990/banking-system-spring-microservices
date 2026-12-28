package com.bankingsystem.customer.dto;

import com.bankingsystem.customer.entity.CustomerStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CustomerDto {
    private Long id;
    private String firstName;
    private String lastName;
    private String username;
    private String email;
    private String phone;
    private String address;
    private boolean active;
    private CustomerStatus status;
    private String statusReason;
    /** "ar" or "en": the language this customer reads the bank in. */
    private String preferredLanguage;
}
