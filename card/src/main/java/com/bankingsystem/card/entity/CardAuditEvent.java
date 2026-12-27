package com.bankingsystem.card.entity;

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
 * The card service's own audit trail: who acted, on which card, what they did. Written in its own
 * transaction so a refused action still leaves the record behind.
 */
@Entity
@Table(name = "card_audit_events")
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Data
public class CardAuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "card_id")
    private Long cardId;

    @Column(nullable = false, length = 40)
    @Enumerated(EnumType.STRING)
    private CardAction action;

    @Column(name = "actor_username", nullable = false)
    private String actorUsername;

    @Column(name = "actor_user_id")
    private Long actorUserId;

    @Column(length = 500)
    private String detail;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
}
