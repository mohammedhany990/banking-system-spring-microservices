package com.bankingsystem.card.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.bankingsystem.card.entity.AuthorisationOutcome;
import com.bankingsystem.card.entity.CardAuthorisation;

@Repository
public interface CardAuthorisationRepository extends JpaRepository<CardAuthorisation, Long> {

    List<CardAuthorisation> findTop50ByCardIdOrderByOccurredAtDesc(Long cardId);

    @Query("""
            select coalesce(sum(a.amountInEgp), 0)
            from CardAuthorisation a
            where a.cardId = :cardId
              and a.outcome = :outcome
              and a.occurredAt >= :since
            """)
    BigDecimal spendSince(@Param("cardId") Long cardId,
            @Param("outcome") AuthorisationOutcome outcome,
            @Param("since") Instant since);
}
