package com.bankingsystem.transaction.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.entity.TransactionType;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    List<Transaction> findByAccountId(Long accountId);

    List<Transaction> findByStatus(TransactionStatus status);

    List<Transaction> findByType(TransactionType type);

    List<Transaction> findByTransactionDateBetween(LocalDateTime from, LocalDateTime to);

    Page<Transaction> findByAccountId(Long accountId, Pageable pageable);

    Page<Transaction> findByAccountIdAndTransactionDateBetween(Long accountId, LocalDateTime from, LocalDateTime to,
            Pageable pageable);

    List<Transaction> findByAccountIdAndTransactionDateBetweenOrderByTransactionDateAsc(Long accountId,
            LocalDateTime from, LocalDateTime to);

    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    /**
     * The account's transactions, narrowed by whatever the person actually asked for. Every
     * filter is optional; a null means "no opinion", which keeps one query for all the
     * combinations instead of one method per combination.
     */
    @Query("""
            select t from Transaction t
            where t.accountId = :accountId
              and (:from is null or t.transactionDate >= :from)
              and (:to is null or t.transactionDate <= :to)
              and (:type is null or t.type = :type)
              and (:minAmount is null or t.amount >= :minAmount)
              and (:maxAmount is null or t.amount <= :maxAmount)
              and (:search is null
                   or lower(t.description) like lower(concat('%', :search, '%'))
                   or lower(t.referenceNumber) like lower(concat('%', :search, '%')))
            """)
    Page<Transaction> search(@Param("accountId") Long accountId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            @Param("type") TransactionType type,
            @Param("minAmount") BigDecimal minAmount,
            @Param("maxAmount") BigDecimal maxAmount,
            @Param("search") String search,
            Pageable pageable);
}
