package com.bankingsystem.user.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.bankingsystem.user.entity.AuditLog;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {
    List<AuditLog> findByUserIdOrderByOccurredAtDesc(Long userId);
    Page<AuditLog> findAllByOrderByOccurredAtDesc(Pageable pageable);
}
