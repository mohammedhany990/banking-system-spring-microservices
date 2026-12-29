package com.bankingsystem.loan.entity;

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
@Table(name = "loan_audit_events")
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class LoanAuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "loan_id")
    private Long loanId;

    @Column(name = "customer_id")
    private Long customerId;

    @Column(nullable = false, length = 60)
    private String action;

    @Column(length = 500)
    private String details;

    @Column(name = "details_code", length = 64)
    private String detailsCode;

    @Column(name = "details_param", length = 255)
    private String detailsParam;

    @Column(name = "details_param_2", length = 255)
    private String detailsParam2;

    @Column(length = 500)
    private String reason;

    @Column(name = "acting_username", nullable = false)
    private String actingUsername;

    @Column(name = "acting_user_id")
    private Long actingUserId;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
}
