package com.bankingsystem.notification.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.bankingsystem.notification.entity.Notification;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    List<Notification> findByCustomerId(Long customerId);

    List<Notification> findByCustomerIdOrderByCreatedAtDesc(Long customerId);

    long countByCustomerIdAndReadFalse(Long customerId);

    @Modifying
    @Query("update Notification n set n.read = true, n.updatedAt = :now "
            + "where n.customerId = :customerId and n.read = false")
    int markAllRead(@Param("customerId") Long customerId, @Param("now") LocalDateTime now);
}
