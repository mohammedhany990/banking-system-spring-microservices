package com.bankingsystem.transaction.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.transaction.entity.StandingOrder;

public interface StandingOrderRepository extends JpaRepository<StandingOrder, Long> {
    List<StandingOrder> findByCustomerId(Long customerId);
    List<StandingOrder> findByActiveTrueAndNextExecutionDateLessThanEqual(LocalDate date);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "update standing_orders set claimed_at = now(), claimed_by = :owner "
            + "where id = :id and (claimed_at is null or claimed_at < now() - interval '10 minutes')",
            nativeQuery = true)
    int claim(@Param("id") Long id, @Param("owner") String owner);
}
