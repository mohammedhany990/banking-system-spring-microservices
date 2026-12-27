package com.bankingsystem.user.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.bankingsystem.user.entity.DeviceSession;

@Repository
public interface DeviceSessionRepository extends JpaRepository<DeviceSession, Long> {

    List<DeviceSession> findByUserIdAndEndedFalseOrderByLastSeenDesc(Long userId);

    Optional<DeviceSession> findByIdAndUserId(Long id, Long userId);

    boolean existsByUserIdAndLabelAndClientTimeZone(Long userId, String label, String clientTimeZone);
}
