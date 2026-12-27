package com.bankingsystem.user.service;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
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
                "REGISTER", "LOGIN_SUCCESS", "LOGIN_FAILED", "SIGN_IN_ADDRESS_CHANGED", "PASSWORD_CHANGED", "PASSWORD_RESET",
                "TOTP_ENABLED", "TOTP_DISABLED", "SESSION_ENDED", "OTHER_SESSIONS_ENDED",
                "ROLE_CHANGED", "USER_SUSPENDED", "USER_REACTIVATED",
                "ACCOUNT_OPENING_APPROVED", "ACCOUNT_OPENING_REJECTED", "ACCOUNTS_FROZEN",
                "ACCOUNTS_REACTIVATED", "LOAN_APPROVED", "LOAN_REJECTED", "CARD_FROZEN", "CARD_UNFROZEN");
    }

    private AuditEntryDto toEntry(AuditLog entry) {
        return new AuditEntryDto(entry.getId(), SOURCE, entry.getOccurredAt(), entry.getUsername(),
                entry.getUserId(), entry.getSubjectCustomerId(), entry.getSubjectUserId(),
                entry.getEventType(), entry.getDetails(), entry.getReason(), entry.getIpAddress());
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
