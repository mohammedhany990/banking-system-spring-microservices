package com.bankingsystem.transaction.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankingsystem.transaction.entity.Beneficiary;

public interface BeneficiaryRepository extends JpaRepository<Beneficiary, Long> {
    List<Beneficiary> findByCustomerId(Long customerId);

    List<Beneficiary> findByCustomerIdAndAccountId(Long customerId, Long accountId);
}
