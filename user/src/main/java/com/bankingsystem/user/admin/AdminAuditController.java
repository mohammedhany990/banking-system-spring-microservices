package com.bankingsystem.user.admin;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.AuditEntryDto;
import com.bankingsystem.user.dto.RecordAuditRequest;
import com.bankingsystem.user.service.AuditService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * This service's slice of the audit log, plus the one write path another service uses to record
 * an admin action in the log this service owns.
 */
@RestController
@RequestMapping("/api/v1/admin/audit")
@RequiredArgsConstructor
public class AdminAuditController {

    private final AuditService auditService;
    private final AdminUserService adminUserService;

    @GetMapping("/entries")
    public ResponseEntity<ApiResponse<Page<AuditEntryDto>>> entries(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        AdminCaller.require();
        return ResponseEntity.ok(ApiResponse.<Page<AuditEntryDto>>builder()
                .success(true)
                .message("Audit entries")
                .data(auditService.search(eventType, actor, from, to, page, size))
                .build());
    }

    @GetMapping("/event-types")
    public ResponseEntity<ApiResponse<List<String>>> eventTypes() {
        AdminCaller.require();
        return ResponseEntity.ok(ApiResponse.<List<String>>builder()
                .success(true)
                .message("Audit event types")
                .data(auditService.eventTypes())
                .build());
    }

    @PostMapping("/entries")
    public ResponseEntity<ApiResponse<Void>> record(@Valid @RequestBody RecordAuditRequest request) {
        adminUserService.recordAction(AdminCaller.require(), request);
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Audit entry recorded")
                .build());
    }
}
