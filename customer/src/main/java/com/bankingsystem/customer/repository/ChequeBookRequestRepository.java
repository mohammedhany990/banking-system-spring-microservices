package com.bankingsystem.customer.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.bankingsystem.customer.entity.ChequeBookRequest;

@Repository
public interface ChequeBookRequestRepository extends JpaRepository<ChequeBookRequest, Long> {

    List<ChequeBookRequest> findByCustomerIdOrderBySubmittedAtDesc(Long customerId);
}
