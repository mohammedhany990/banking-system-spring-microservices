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

@Entity
@Table(name = "audit_log")
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant occurredAt;

    private Long userId;

    private String username;

    @Column(nullable = false)
    private String eventType;

    @Column(length = 500)
    private String details;

    private String ipAddress;

    @Column(name = "subject_customer_id")
    private Long subjectCustomerId;

    @Column(name = "subject_user_id")
    private Long subjectUserId;

    @Column(length = 500)
    private String reason;
}
