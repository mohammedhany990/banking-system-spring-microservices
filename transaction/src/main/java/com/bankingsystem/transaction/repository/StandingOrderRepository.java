package com.bankingsystem.transaction.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankingsystem.transaction.entity.StandingOrder;

public interface StandingOrderRepository extends JpaRepository<StandingOrder, Long> {
    List<StandingOrder> findByCustomerId(Long customerId);
    List<StandingOrder> findByActiveTrueAndNextExecutionDateLessThanEqual(LocalDate date);
}
