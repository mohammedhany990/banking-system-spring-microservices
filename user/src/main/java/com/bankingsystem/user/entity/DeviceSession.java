package com.bankingsystem.user.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One sign-in: a device the customer signed in from, alive until they sign out, end it, or a
 * password change ends it. Every access and refresh token issued during the sign-in belongs to
 * this session, so ending it ends the whole family rather than one token.
 */
@Entity
@Table(name = "device_sessions")
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class DeviceSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 120)
    private String label;

    @Column(name = "client_time_zone", length = 64)
    private String clientTimeZone;

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Column(name = "first_seen", nullable = false)
    private Instant firstSeen;

    @Column(name = "last_seen", nullable = false)
    private Instant lastSeen;

    @Column(nullable = false)
    private boolean ended;

    @Column(name = "ended_at")
    private Instant endedAt;
}
