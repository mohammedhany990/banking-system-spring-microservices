package com.bankingsystem.loan.service;

import java.time.Instant;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.contract.AuditEntryDto;
import com.bankingsystem.loan.entity.LoanAuditEvent;
import com.bankingsystem.loan.repository.LoanAuditEventRepository;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

import lombok.RequiredArgsConstructor;

/**
 * This service's audit table: what an administrator decided about a loan, and why.
 */
@Service
@RequiredArgsConstructor
public class LoanAuditTrail {

    private static final String SOURCE = "loan";

    private final LoanAuditEventRepository loanAuditEventRepository;

    @Transactional
    public void record(Long loanId, Long customerId, String action, String details, String detailsCode,
            String detailsParam, String detailsParam2, String reason) {
        AuthenticatedCaller caller = CallerContext.current();
        loanAuditEventRepository.save(LoanAuditEvent.builder()
                .loanId(loanId)
                .customerId(customerId)
                .action(action)
                .details(details)
                .detailsCode(detailsCode)
                .detailsParam(detailsParam)
                .detailsParam2(detailsParam2)
                .reason(reason)
                .actingUsername(caller == null ? "system" : caller.username())
                .actingUserId(caller == null ? null : caller.userId())
                .occurredAt(Instant.now())
                .build());
    }

    @Transactional(readOnly = true)
    public Page<AuditEntryDto> search(String action, String actor, Instant from, Instant to, int page, int size) {
        Specification<LoanAuditEvent> filter = (root, query, builder) -> builder.conjunction();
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
        return loanAuditEventRepository.findAll(filter, request).map(event -> new AuditEntryDto(
                event.getId(), SOURCE, event.getOccurredAt(), event.getActingUsername(), event.getActingUserId(),
                event.getCustomerId(), null, event.getAction(), event.getDetails(), event.getDetailsCode(),
                event.getDetailsParam(), event.getDetailsParam2(), event.getReason(), null));
    }
}
