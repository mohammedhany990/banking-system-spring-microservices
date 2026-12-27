package com.bankingsystem.admin.controller;

import java.time.Instant;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.admin.service.AuditTrail;
import com.bankingsystem.contract.ApiResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/audit")
@RequiredArgsConstructor
public class AdminAuditController {

    private final AuditTrail auditTrail;

    @GetMapping
    public ResponseEntity<ApiResponse<AuditTrail.Page>> read(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return ResponseEntity.ok(ApiResponse.<AuditTrail.Page>builder()
                .success(true)
                .message("Audit log")
                .data(auditTrail.read(eventType, actor, from, to, page, size))
                .build());
    }
}
