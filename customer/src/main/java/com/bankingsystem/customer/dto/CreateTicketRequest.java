package com.bankingsystem.customer.dto;

import com.bankingsystem.customer.entity.TicketCategory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class CreateTicketRequest {

    @NotBlank(message = "Give the ticket a subject")
    @Size(max = 200, message = "A subject is at most 200 characters")
    private String subject;

    @NotBlank(message = "Describe what happened")
    @Size(max = 2000, message = "A description is at most 2000 characters")
    private String description;

    @NotNull(message = "Choose what the ticket is about")
    private TicketCategory category;
}
