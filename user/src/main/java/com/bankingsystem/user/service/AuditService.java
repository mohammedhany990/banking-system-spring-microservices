package com.bankingsystem.user.service;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.bankingsystem.user.entity.AuditLog;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.repository.AuditLogRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuditService {

    /**
     * The one header this service accepts an address from. The gateway writes it, after deciding
     * the address from the connection rather than from anything the caller sent, and removes every
     * other forwarding header. X-Forwarded-For is deliberately not read here: its first entry is
     * whatever the caller typed.
     */
    static final String CLIENT_IP_HEADER = "X-Client-IP";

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
            String decided = ipLiteral(servlet.getRequest().getHeader(CLIENT_IP_HEADER));
            if (decided != null) {
                return decided;
            }
            return servlet.getRequest().getRemoteAddr();
        }
        return null;
    }

    /** An IP literal, or null. Anything else in the header is ignored rather than recorded. */
    static String ipLiteral(String candidate) {
        if (!StringUtils.hasText(candidate)) {
            return null;
        }
        String value = candidate.trim();
        if (value.startsWith("[") && value.endsWith("]")) {
            value = value.substring(1, value.length() - 1);
        }
        if (value.isEmpty() || value.length() > 45 || !value.matches("[0-9a-fA-F:.]+")) {
            return null;
        }
        if (value.indexOf(':') < 0 && !value.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            return null;
        }
        try {
            return InetAddress.getByName(value).getHostAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }
}
