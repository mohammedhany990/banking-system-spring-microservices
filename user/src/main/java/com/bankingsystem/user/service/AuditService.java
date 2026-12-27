package com.bankingsystem.user.service;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.bankingsystem.user.entity.AuditLog;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.repository.AuditLogRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public void record(User user, String eventType, String details) {
        record(user == null ? null : user.getId(), user == null ? null : user.getUsername(), eventType, details);
    }

    public void record(Long userId, String username, String eventType, String details) {
        auditLogRepository.save(AuditLog.builder()
                .occurredAt(Instant.now())
                .userId(userId)
                .username(username)
                .eventType(eventType)
                .details(details)
                .ipAddress(clientIp())
                .build());
    }

    private String clientIp() {
        var attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            String forwarded = servlet.getRequest().getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
            return servlet.getRequest().getRemoteAddr();
        }
        return null;
    }
}
