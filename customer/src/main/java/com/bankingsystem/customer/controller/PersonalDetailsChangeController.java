package com.bankingsystem.customer.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.customer.dto.CreateDetailsChangeRequest;
import com.bankingsystem.customer.dto.DecisionRequest;
import com.bankingsystem.customer.dto.PersonalDetailsChangeDto;
import com.bankingsystem.customer.service.PersonalDetailsChangeService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/details-changes")
@RequiredArgsConstructor
public class PersonalDetailsChangeController {

    private final PersonalDetailsChangeService personalDetailsChangeService;

    @PostMapping
    public ResponseEntity<ApiResponse<PersonalDetailsChangeDto>> submit(
            @Valid @RequestBody CreateDetailsChangeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(personalDetailsChangeService.submit(request)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<PersonalDetailsChangeDto>>> mine() {
        return ResponseEntity.ok(ApiResponse.ok(personalDetailsChangeService.mine()));
    }

    @PutMapping("/{id}/withdraw")
    public ResponseEntity<ApiResponse<PersonalDetailsChangeDto>> withdraw(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(personalDetailsChangeService.withdraw(id)));
    }

    @PutMapping("/{id}/approve")
    public ResponseEntity<ApiResponse<PersonalDetailsChangeDto>> approve(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(personalDetailsChangeService.approve(id)));
    }

    @PutMapping("/{id}/reject")
    public ResponseEntity<ApiResponse<PersonalDetailsChangeDto>> reject(@PathVariable Long id,
            @Valid @RequestBody(required = false) DecisionRequest decision) {
        return ResponseEntity.ok(ApiResponse.ok(
                personalDetailsChangeService.reject(id, decision == null ? null : decision.getReason())));
    }
}
