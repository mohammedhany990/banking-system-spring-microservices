package com.bankingsystem.transaction.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.math.BigDecimal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.entity.TransactionType;

public interface TransactionRepository extends JpaRepository<Transaction, Long>, JpaSpecificationExecutor<Transaction> {

    List<Transaction> findByAccountId(Long accountId);

    List<Transaction> findByStatus(TransactionStatus status);

    List<Transaction> findByType(TransactionType type);

    List<Transaction> findByTransactionDateBetween(LocalDateTime from, LocalDateTime to);

    Page<Transaction> findByAccountId(Long accountId, Pageable pageable);

    Page<Transaction> findByAccountIdInAndType(List<Long> accountIds, TransactionType type, Pageable pageable);

    Page<Transaction> findByAccountIdAndTransactionDateBetween(Long accountId, LocalDateTime from, LocalDateTime to,
            Pageable pageable);

    List<Transaction> findByAccountIdAndTransactionDateBetweenOrderByTransactionDateAsc(Long accountId,
            LocalDateTime from, LocalDateTime to);

    /** The whole ledger in the order it happened, which is the order a statement is read in. */
    List<Transaction> findByAccountIdOrderByTransactionDateAscIdAsc(Long accountId);

    Page<Transaction> findByTypeInOrderByIdDesc(List<TransactionType> types, Pageable pageable);

    Page<Transaction> findByAccountIdAndTypeInOrderByIdDesc(Long accountId, List<TransactionType> types,
            Pageable pageable);

    boolean existsByReversalOfId(Long reversalOfId);

    /** A request this customer already made, which is what makes a retry safe. */
    Optional<Transaction> findByCustomerIdAndIdempotencyKey(Long customerId, String idempotencyKey);

    /**
     * What these accounts sent out in a period, so a transfer ceiling can be measured against it.
     * A transfer that has been reserved but not finished counts: its money is already spoken for.
     */
    @Query("""
            select coalesce(sum(t.amount), 0) from Transaction t
            where t.accountId in :accountIds
              and t.direction = com.bankingsystem.transaction.entity.TransactionDirection.OUT
              and t.type = com.bankingsystem.transaction.entity.TransactionType.TRANSFER
              and t.status in (com.bankingsystem.transaction.entity.TransactionStatus.COMPLETED,
                               com.bankingsystem.transaction.entity.TransactionStatus.PENDING)
              and t.transactionDate >= :from and t.transactionDate < :to
            """)
    BigDecimal sumTransferredOut(@Param("accountIds") List<Long> accountIds,
            @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

}
