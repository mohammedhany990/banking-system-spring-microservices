package com.bankingsystem.user.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.user.entity.AuditLog;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.user.repository.AuditLogRepository;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/audit")
@RequiredArgsConstructor
public class AuditController {

    private final AuditLogRepository auditLogRepository;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<java.util.List<AuditLog>>> myEvents(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(ApiResponse.<java.util.List<AuditLog>>builder()
                .success(true)
                .message("Audit events fetched")
                .data(auditLogRepository.findByUserIdOrderByOccurredAtDesc(user.getId()))
                .build());
    }

}
