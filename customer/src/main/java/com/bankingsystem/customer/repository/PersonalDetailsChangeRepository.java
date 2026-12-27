package com.bankingsystem.customer.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.bankingsystem.customer.entity.PersonalDetailsChange;

@Repository
public interface PersonalDetailsChangeRepository extends JpaRepository<PersonalDetailsChange, Long> {

    List<PersonalDetailsChange> findByCustomerIdOrderBySubmittedAtDesc(Long customerId);
}
