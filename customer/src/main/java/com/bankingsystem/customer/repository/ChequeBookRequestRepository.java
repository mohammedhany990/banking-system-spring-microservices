package com.bankingsystem.customer.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.bankingsystem.customer.entity.ChequeBookRequest;
import com.bankingsystem.customer.entity.ChequeBookStatus;

@Repository
public interface ChequeBookRequestRepository extends JpaRepository<ChequeBookRequest, Long> {

    List<ChequeBookRequest> findByCustomerIdOrderBySubmittedAtDesc(Long customerId);

    long countByAccountIdAndStatusIn(Long accountId, Collection<ChequeBookStatus> statuses);

    long countByCustomerIdAndStatusIn(Long customerId, Collection<ChequeBookStatus> statuses);
}
