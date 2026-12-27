package com.bankingsystem.transaction.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.bankingsystem.transaction.entity.TransferLimit;

public interface TransferLimitRepository extends JpaRepository<TransferLimit, Long> {

    Optional<TransferLimit> findByCustomerId(Long customerId);

    /**
     * The customer's ceiling row, locked until the transaction that reads it ends, so the total it
     * is measured against cannot change under it.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from TransferLimit l where l.customerId = :customerId")
    Optional<TransferLimit> findByCustomerIdForUpdate(@Param("customerId") Long customerId);
}
