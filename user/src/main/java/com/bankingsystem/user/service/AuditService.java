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
     * other forwarding header. X-Forwarded-For is deliberately not read first here: its first
     * entry is whatever the caller typed.
     */
    static final String CLIENT_IP_HEADER = "X-Client-IP";

    /** What nginx overwrites with the connection it accepted, for a call that skips the gateway. */
    static final String PROXY_CLIENT_IP_HEADER = "X-Real-IP";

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
     * throttle. The gateway writes the address it resolved into X-Client-IP after dropping any
     * value the caller sent, and nginx overwrites X-Real-IP with the connection it accepted, so
     * those two are read first and only as an IP literal. The chain is the last resort, for a call
     * that reached this service with neither: its first entry is whatever the caller typed, its
     * last is the hop the nearest proxy appended.
     */
    public String clientIp() {
        var attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            var request = servlet.getRequest();
            String decided = ipLiteral(request.getHeader(CLIENT_IP_HEADER));
            if (decided != null) {
                return decided;
            }
            String proxied = ipLiteral(request.getHeader(PROXY_CLIENT_IP_HEADER));
            if (proxied != null) {
                return proxied;
            }
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                String[] hops = forwarded.split(",");
                String last = ipLiteral(hops[hops.length - 1]);
                if (last != null) {
                    return last;
                }
            }
            return request.getRemoteAddr();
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
