package com.bankingsystem.transaction.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankingsystem.transaction.entity.TransferConfirmation;

public interface TransferConfirmationRepository extends JpaRepository<TransferConfirmation, Long> {

    Optional<TransferConfirmation> findByIdAndCustomerId(Long id, Long customerId);
}
