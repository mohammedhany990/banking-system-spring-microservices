package com.bankingsystem.user.dto;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SessionDto {

    private Long id;
    private String label;
    /** The city part of the time zone the device reported, or null when it reported none. */
    private String location;
    private String clientTimeZone;
    private String ipAddress;
    private Instant firstSeen;
    private Instant lastSeen;
    private boolean current;
}
