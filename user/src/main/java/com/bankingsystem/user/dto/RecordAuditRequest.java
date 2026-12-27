package com.bankingsystem.user.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * What another service reports to this one after an admin did something. The actor is taken from
 * the caller's token, never from these fields: the caller may only describe the action.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RecordAuditRequest {

    @NotBlank
    private String eventType;

    @NotBlank
    private String details;

    private String reason;
    private Long subjectCustomerId;
    private Long subjectUserId;
}
