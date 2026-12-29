package com.bankingsystem.user.service;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.contract.AuditEntryDto;
import com.bankingsystem.user.entity.AuditLog;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.repository.AuditLogRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuditService {

    private static final String SOURCE = "user";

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
        record(user, eventType, details, null, null);
    }

    /** The same event with the name a screen needs to say it in the reader's language. */
    public void record(User user, String eventType, String details, String detailsCode) {
        record(user, eventType, details, detailsCode, null);
    }

    public void record(User user, String eventType, String details, String detailsCode, String detailsParam) {
        record(user == null ? null : user.getId(), user == null ? null : user.getUsername(), eventType, details,
                detailsCode, detailsParam);
    }

    public void record(Long userId, String username, String eventType, String details, String detailsCode,
            String detailsParam) {
        auditLogRepository.save(AuditLog.builder()
                .occurredAt(Instant.now())
                .userId(userId)
                .username(username)
                .eventType(eventType)
                .details(details)
                .detailsCode(detailsCode)
                .detailsParam(detailsParam)
                .ipAddress(clientIp())
                .build());
    }

    public void record(Long userId, String username, String eventType, String details) {
        record(userId, username, eventType, details, null, null);
    }

    /**
     * An action an administrator took on someone else's account: who acted (from their token),
     * which customer it touched, what was done and the reason they gave.
     */
    public void recordAdminAction(AuthenticatedCaller actor, String eventType, String details, String reason,
            Long subjectCustomerId, Long subjectUserId) {
        auditLogRepository.save(AuditLog.builder()
                .occurredAt(Instant.now())
                .userId(actor.userId())
                .username(actor.username())
                .eventType(eventType)
                .details(details)
                .reason(reason)
                .subjectCustomerId(subjectCustomerId)
                .subjectUserId(subjectUserId)
                .ipAddress(clientIp())
                .build());
    }

    public Page<AuditEntryDto> search(String eventType, String actor, Instant from, Instant to,
            int page, int size) {
        Specification<AuditLog> filter = (root, query, builder) -> builder.conjunction();
        if (eventType != null && !eventType.isBlank()) {
            filter = filter.and((root, query, builder) ->
                    builder.equal(builder.upper(root.get("eventType")), eventType.trim().toUpperCase()));
        }
        if (actor != null && !actor.isBlank()) {
            String term = "%" + actor.trim().toLowerCase() + "%";
            filter = filter.and((root, query, builder) ->
                    builder.like(builder.lower(root.get("username")), term));
        }
        if (from != null) {
            filter = filter.and((root, query, builder) -> builder.greaterThanOrEqualTo(root.get("occurredAt"), from));
        }
        if (to != null) {
            filter = filter.and((root, query, builder) -> builder.lessThanOrEqualTo(root.get("occurredAt"), to));
        }
        PageRequest request = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                Sort.by(Sort.Direction.DESC, "occurredAt"));
        return auditLogRepository.findAll(filter, request).map(this::toEntry);
    }

    public List<String> eventTypes() {
        return List.of(
                "REGISTER", "EMAIL_VERIFIED", "LOGIN_SUCCESS", "LOGIN_FAILED", "SIGN_IN_ADDRESS_CHANGED", "PASSWORD_CHANGED", "PASSWORD_RESET",
                "TOTP_ENABLED", "TOTP_DISABLED", "SESSION_ENDED", "OTHER_SESSIONS_ENDED",
                "ROLE_CHANGED", "USER_SUSPENDED", "USER_REACTIVATED",
                "ACCOUNT_OPENING_APPROVED", "ACCOUNT_OPENING_REJECTED", "ACCOUNTS_FROZEN",
                "ACCOUNTS_REACTIVATED", "LOAN_APPROVED", "LOAN_REJECTED", "CARD_FROZEN", "CARD_UNFROZEN");
    }

    private AuditEntryDto toEntry(AuditLog entry) {
        return new AuditEntryDto(entry.getId(), SOURCE, entry.getOccurredAt(), entry.getUsername(),
                entry.getUserId(), entry.getSubjectCustomerId(), entry.getSubjectUserId(),
                entry.getEventType(), entry.getDetails(), entry.getDetailsCode(), entry.getDetailsParam(),
                null, entry.getReason(), entry.getIpAddress());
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
