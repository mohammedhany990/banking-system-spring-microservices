package com.bankingsystem.transaction.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankingsystem.transaction.entity.ScheduledTransfer;

public interface ScheduledTransferRepository extends JpaRepository<ScheduledTransfer, Long> {

    List<ScheduledTransfer> findByCustomerIdOrderByExecuteOnDesc(Long customerId);

    List<ScheduledTransfer> findByStatusAndExecuteOnLessThanEqual(ScheduledTransfer.Status status, LocalDate date);

    List<ScheduledTransfer> findByCustomerIdAndStatusOrderByExecuteOnAsc(Long customerId,
            ScheduledTransfer.Status status);
}
