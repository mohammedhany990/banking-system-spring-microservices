package com.bankingsystem.admin.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

import com.bankingsystem.admin.client.AccountAdminClient;
import com.bankingsystem.admin.client.LoanAdminClient;
import com.bankingsystem.admin.client.UserAdminClient;
import com.bankingsystem.admin.dto.PageView;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.AuditEntryDto;

import lombok.RequiredArgsConstructor;

/**
 * The system-wide audit log. Each service keeps its own table and this reads them all at request
 * time, then sorts the union newest first: there is no shared log to post to and no queue in the
 * middle, so a read cannot lose an event.
 */
@Service
@RequiredArgsConstructor
public class AuditTrail {

    private final UserAdminClient userAdminClient;
    private final AccountAdminClient accountAdminClient;
    private final LoanAdminClient loanAdminClient;

    public record Page(List<AuditEntryDto> entries, long totalElements, int totalPages, int number, int size) {
    }

    public Page read(String eventType, String actor, Instant from, Instant to, int page, int size) {
        AdminGate.require();
        int perSource = (Math.max(page, 0) + 1) * Math.max(size, 1);
        List<AuditEntryDto> merged = new ArrayList<>();
        long total = 0;

        PageView<AuditEntryDto> fromUsers = data(userAdminClient.audit(blankToNull(eventType), blankToNull(actor), 0, perSource));
        merged.addAll(fromUsers.content());
        total += fromUsers.totalElements();

        AccountAdminClient.PageEnvelope<AuditEntryDto> fromAccounts = data(
                accountAdminClient.audit(blankToNull(eventType), blankToNull(actor), 0, perSource));
        merged.addAll(fromAccounts.content());
        total += fromAccounts.totalElements();

        AccountAdminClient.PageEnvelope<AuditEntryDto> fromLoans = data(
                loanAdminClient.audit(blankToNull(eventType), blankToNull(actor), 0, perSource));
        merged.addAll(fromLoans.content());
        total += fromLoans.totalElements();

        List<AuditEntryDto> ordered = merged.stream()
                .filter(entry -> entry.occurredAt() != null)
                .filter(entry -> from == null || !entry.occurredAt().isBefore(from))
                .filter(entry -> to == null || !entry.occurredAt().isAfter(to))
                .sorted(Comparator.comparing(AuditEntryDto::occurredAt).reversed())
                .toList();

        int fromIndex = Math.min(Math.max(page, 0) * Math.max(size, 1), ordered.size());
        int toIndex = Math.min(fromIndex + Math.max(size, 1), ordered.size());
        int pages = (int) Math.ceil(ordered.isEmpty() ? 0 : (double) ordered.size() / Math.max(size, 1));
        return new Page(ordered.subList(fromIndex, toIndex), total, pages, Math.max(page, 0), Math.max(size, 1));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private <T> T data(ApiResponse<T> response) {
        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new IllegalStateException("The audit source answered without data");
        }
        return response.getData();
    }
}
