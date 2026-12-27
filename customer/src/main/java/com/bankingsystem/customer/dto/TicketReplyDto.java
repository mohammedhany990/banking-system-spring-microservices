package com.bankingsystem.customer.dto;

import java.time.Instant;

import com.bankingsystem.customer.entity.ReplyAuthor;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class TicketReplyDto {

    private Long id;
    private ReplyAuthor author;
    private String body;
    private Instant createdAt;
}
