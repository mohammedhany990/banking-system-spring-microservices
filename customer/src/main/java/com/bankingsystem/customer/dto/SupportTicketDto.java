package com.bankingsystem.customer.dto;

import java.time.Instant;

import com.bankingsystem.customer.entity.TicketCategory;
import com.bankingsystem.customer.entity.TicketStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class SupportTicketDto {

    private Long id;
    private String reference;
    private String subject;
    private String description;
    private TicketCategory category;
    private TicketStatus status;
    private Instant createdAt;
    private Instant updatedAt;
}
