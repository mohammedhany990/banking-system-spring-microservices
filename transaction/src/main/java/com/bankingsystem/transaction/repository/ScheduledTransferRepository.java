package com.bankingsystem.transaction.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.transaction.entity.ScheduledTransfer;

public interface ScheduledTransferRepository extends JpaRepository<ScheduledTransfer, Long> {

    List<ScheduledTransfer> findByCustomerIdOrderByExecuteOnDesc(Long customerId);

    List<ScheduledTransfer> findByStatusAndExecuteOnLessThanEqual(ScheduledTransfer.Status status, LocalDate date);

    List<ScheduledTransfer> findByCustomerIdAndStatusOrderByExecuteOnAsc(Long customerId,
            ScheduledTransfer.Status status);

    List<ScheduledTransfer> findByCustomerIdAndStatusInOrderByExecuteOnAsc(Long customerId,
            List<ScheduledTransfer.Status> statuses);

    /**
     * Claims one row for sending. The update only lands when the row is still waiting, so of two
     * senders that picked the same row exactly one gets a 1 back and the other gets 0.
     */
    @Modifying
    @Transactional
    @Query("""
            update ScheduledTransfer s
               set s.status = com.bankingsystem.transaction.entity.ScheduledTransfer.Status.EXECUTING,
                   s.claimedAt = :now
             where s.id = :id
               and s.status = com.bankingsystem.transaction.entity.ScheduledTransfer.Status.SCHEDULED
            """)
    int claim(@Param("id") Long id, @Param("now") LocalDateTime now);

    /**
     * Puts back a claim whose sender never came back, so the transfer is retried instead of sitting
     * claimed forever. The send is idempotent by its own key, so a retry cannot move money twice.
     */
    @Modifying
    @Transactional
    @Query("""
            update ScheduledTransfer s
               set s.status = com.bankingsystem.transaction.entity.ScheduledTransfer.Status.SCHEDULED,
                   s.claimedAt = null
             where s.status = com.bankingsystem.transaction.entity.ScheduledTransfer.Status.EXECUTING
               and s.claimedAt < :staleBefore
            """)
    int releaseStaleClaims(@Param("staleBefore") LocalDateTime staleBefore);
}
