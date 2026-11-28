package com.bankingsystem.user.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.user.entity.AuditLog;
import com.bankingsystem.user.entity.Role;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.helper.ApiResponse;
import com.bankingsystem.user.repository.AuditLogRepo;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/audit")
@RequiredArgsConstructor
public class AuditController {

    private final AuditLogRepo auditLogRepo;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<java.util.List<AuditLog>>> myEvents(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(ApiResponse.<java.util.List<AuditLog>>builder()
                .success(true)
                .message("Audit events fetched")
                .data(auditLogRepo.findByUserIdOrderByOccurredAtDesc(user.getId()))
                .build());
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<AuditLog>>> allEvents(
            @AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        if (user.getRole() != Role.ADMIN) {
            return ResponseEntity.status(403).body(ApiResponse.<Page<AuditLog>>builder()
                    .success(false)
                    .message("Only administrators can view the full audit log")
                    .build());
        }
        return ResponseEntity.ok(ApiResponse.<Page<AuditLog>>builder()
                .success(true)
                .message("Audit events fetched")
                .data(auditLogRepo.findAllByOrderByOccurredAtDesc(
                        PageRequest.of(page, Math.min(Math.max(size, 1), 200))))
                .build());
    }
}
