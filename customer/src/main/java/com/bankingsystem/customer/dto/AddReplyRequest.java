package com.bankingsystem.customer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class AddReplyRequest {

    @NotBlank(message = "Write a reply")
    @Size(max = 2000, message = "A reply is at most 2000 characters")
    private String body;
}
