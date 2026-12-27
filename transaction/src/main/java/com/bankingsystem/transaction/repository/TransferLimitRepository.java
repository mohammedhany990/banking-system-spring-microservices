package com.bankingsystem.transaction.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankingsystem.transaction.entity.TransferLimit;

public interface TransferLimitRepository extends JpaRepository<TransferLimit, Long> {

    Optional<TransferLimit> findByCustomerId(Long customerId);
}
