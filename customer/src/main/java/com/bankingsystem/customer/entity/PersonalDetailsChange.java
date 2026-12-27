package com.bankingsystem.customer.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A request to change an email, a phone number or an address. It keeps the value the bank holds
 * at the moment of asking next to the value asked for, so a reviewer sees both and nothing is
 * rewritten silently.
 */
@Entity
@Table(name = "personal_details_changes")
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Data
public class PersonalDetailsChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, length = 24)
    private String reference;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(nullable = false, length = 16)
    @Enumerated(EnumType.STRING)
    private ChangeStatus status;

    @Column(name = "current_email", length = 255)
    private String currentEmail;

    @Column(name = "current_phone", length = 40)
    private String currentPhone;

    @Column(name = "current_address", length = 255)
    private String currentAddress;

    @Column(name = "requested_email", length = 255)
    private String requestedEmail;

    @Column(name = "requested_phone", length = 40)
    private String requestedPhone;

    @Column(name = "requested_address", length = 255)
    private String requestedAddress;

    @Column(name = "submitted_at", nullable = false)
    private Instant submittedAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_reason", length = 500)
    private String decisionReason;
}
