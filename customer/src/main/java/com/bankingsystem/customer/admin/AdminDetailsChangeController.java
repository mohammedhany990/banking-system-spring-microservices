package com.bankingsystem.customer.admin;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.customer.dto.DecisionRequest;
import com.bankingsystem.customer.dto.PersonalDetailsChangeDto;
import com.bankingsystem.customer.service.PersonalDetailsChangeService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/details-changes")
@RequiredArgsConstructor
public class AdminDetailsChangeController {

    private final PersonalDetailsChangeService personalDetailsChangeService;

    @PutMapping("/{id}/approve")
    public ResponseEntity<ApiResponse<PersonalDetailsChangeDto>> approve(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(personalDetailsChangeService.approve(id)));
    }

    @PutMapping("/{id}/reject")
    public ResponseEntity<ApiResponse<PersonalDetailsChangeDto>> reject(@PathVariable Long id,
            @RequestBody(required = false) DecisionRequest decision) {
        return ResponseEntity.ok(ApiResponse.ok(
                personalDetailsChangeService.reject(id, decision == null ? null : decision.getReason())));
    }
}
