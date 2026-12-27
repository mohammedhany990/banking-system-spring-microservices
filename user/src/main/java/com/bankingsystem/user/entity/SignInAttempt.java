package com.bankingsystem.user.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One attempt to sign in, successful or not. The customer reads this list to notice an attempt
 * that was not them, which is why a failed attempt keeps the device label and the address it
 * came from.
 */
@Entity
@Table(name = "sign_in_attempts")
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SignInAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(nullable = false)
    private String username;

    @Column(nullable = false)
    private boolean succeeded;

    @Column(name = "failure_code", length = 60)
    private String failureCode;

    @Column(name = "device_label", length = 120)
    private String deviceLabel;

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Column(name = "attempted_at", nullable = false)
    private Instant attemptedAt;
}
