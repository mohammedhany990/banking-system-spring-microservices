package com.bankingsystem.card.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;

import com.bankingsystem.card.entity.Card;

@Repository
public interface CardRepository extends JpaRepository<Card, Long> {

    List<Card> findByAccountId(Long accountId);

    /**
     * The card, locked until the transaction that took it ends.
     *
     * A payment is decided against what the card has already spent this period, and that figure is
     * only true if nothing else can spend between the reading and the writing. Taking the row lock
     * first is what makes two payments arriving at the same moment queue instead of both reading
     * the same spend and both passing a limit that only one of them fits under.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Card c where c.id = :id")
    Optional<Card> findByIdForAuthorisation(@Param("id") Long id);
}
