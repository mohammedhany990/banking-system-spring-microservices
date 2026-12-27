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

    /**
     * The address of the person who made the call, for the audit trail and for the sign-in
     * throttle. The gateway writes the address it resolved into X-Client-Ip after dropping any
     * value the caller sent; nginx overwrites X-Real-IP with the connection it accepted. Both are
     * trustworthy in a way that a client-supplied X-Forwarded-For chain is not, so the chain is
     * only the fallback for a call that reached this service without either.
     */
    public String clientIp() {
        var attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            var request = servlet.getRequest();
            String resolved = firstPresent(request.getHeader("X-Client-Ip"), request.getHeader("X-Real-IP"));
            if (resolved != null) {
                return resolved;
            }
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                String[] hops = forwarded.split(",");
                String last = hops[hops.length - 1].trim();
                if (!last.isEmpty()) {
                    return last;
                }
            }
            return request.getRemoteAddr();
        }
        return null;
    }

    private String firstPresent(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                return candidate.trim();
            }
        }
        return null;
    }
}
