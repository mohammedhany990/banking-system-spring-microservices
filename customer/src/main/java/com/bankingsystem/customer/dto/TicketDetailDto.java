package com.bankingsystem.customer.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A ticket with its whole conversation, which is what the customer opens to follow it. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class TicketDetailDto {

    private SupportTicketDto ticket;
    private List<TicketReplyDto> replies;
}
