package com.bankingsystem.card.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.bankingsystem.card.entity.CardAuditEvent;

@Repository
public interface CardAuditEventRepository extends JpaRepository<CardAuditEvent, Long> {

    List<CardAuditEvent> findByCardIdOrderByOccurredAtDesc(Long cardId);
}
