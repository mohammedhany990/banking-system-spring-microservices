package com.bankingsystem.account.service;

import java.time.Instant;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.account.entity.AccountAuditEvent;
import com.bankingsystem.account.repository.AccountAuditEventRepository;
import com.bankingsystem.contract.AuditEntryDto;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

import lombok.RequiredArgsConstructor;

/**
 * This service's audit table. Every admin action on an account lands here with the admin who did
 * it, the account and customer it touched, what was done and the reason given.
 */
@Service
@RequiredArgsConstructor
public class AccountAuditTrail {

    private static final String SOURCE = "account";

    private final AccountAuditEventRepository accountAuditEventRepository;

    @Transactional
    public void record(Long accountId, Long customerId, String action, String details, String reason) {
        record(accountId, customerId, action, details, null, null, reason);
    }

    @Transactional
    public void record(Long accountId, Long customerId, String action, String details, String detailsCode,
            String detailsParam, String reason) {
        AuthenticatedCaller caller = CallerContext.current();
        accountAuditEventRepository.save(AccountAuditEvent.builder()
                .accountId(accountId)
                .customerId(customerId)
                .action(action)
                .details(details)
                .detailsCode(detailsCode)
                .detailsParam(detailsParam)
                .reason(reason)
                .actingUsername(caller == null ? "system" : caller.username())
                .actingUserId(caller == null ? null : caller.userId())
                .occurredAt(Instant.now())
                .build());
    }

    @Transactional(readOnly = true)
    public Page<AuditEntryDto> search(String action, String actor, Instant from, Instant to, int page, int size) {
        Specification<AccountAuditEvent> filter = (root, query, builder) -> builder.conjunction();
        if (action != null && !action.isBlank()) {
            filter = filter.and((root, query, builder) ->
                    builder.equal(builder.upper(root.get("action")), action.trim().toUpperCase()));
        }
        if (actor != null && !actor.isBlank()) {
            String term = "%" + actor.trim().toLowerCase() + "%";
            filter = filter.and((root, query, builder) ->
                    builder.like(builder.lower(root.get("actingUsername")), term));
        }
        if (from != null) {
            filter = filter.and((root, query, builder) -> builder.greaterThanOrEqualTo(root.get("occurredAt"), from));
        }
        if (to != null) {
            filter = filter.and((root, query, builder) -> builder.lessThanOrEqualTo(root.get("occurredAt"), to));
        }
        PageRequest request = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                Sort.by(Sort.Direction.DESC, "occurredAt"));
        return accountAuditEventRepository.findAll(filter, request).map(event -> new AuditEntryDto(
                event.getId(), SOURCE, event.getOccurredAt(), event.getActingUsername(), event.getActingUserId(),
                event.getCustomerId(), null, event.getAction(), event.getDetails(), event.getDetailsCode(),
                event.getDetailsParam(), null, event.getReason(), null));
    }
}
