package com.bankingsystem.user.admin;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.user.dto.AdminUserDto;
import com.bankingsystem.user.dto.RoleChangeRequest;
import com.bankingsystem.user.dto.UserStatusRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Users and roles, for an administrator only. Each method passes AdminCaller first. */
@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserService adminUserService;

    @GetMapping
    public ResponseEntity<ApiResponse<Page<AdminUserDto>>> search(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AdminCaller.require();
        return ResponseEntity.ok(ApiResponse.<Page<AdminUserDto>>builder()
                .success(true)
                .message("Users")
                .data(adminUserService.search(search, page, size))
                .build());
    }

    @PatchMapping("/{userId}/role")
    public ResponseEntity<ApiResponse<AdminUserDto>> changeRole(@PathVariable Long userId,
            @Valid @RequestBody RoleChangeRequest request) {
        return ResponseEntity.ok(ApiResponse.<AdminUserDto>builder()
                .success(true)
                .message("Role changed")
                .data(adminUserService.changeRole(AdminCaller.require(), userId, request))
                .build());
    }

    @PatchMapping("/by-customer/{customerId}/status")
    public ResponseEntity<ApiResponse<AdminUserDto>> setStatusByCustomer(@PathVariable Long customerId,
            @Valid @RequestBody UserStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.<AdminUserDto>builder()
                .success(true)
                .message("Status changed")
                .data(adminUserService.setActiveByCustomer(AdminCaller.require(), customerId, request))
                .build());
    }

    @PatchMapping("/{userId}/status")
    public ResponseEntity<ApiResponse<AdminUserDto>> setStatus(@PathVariable Long userId,
            @Valid @RequestBody UserStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.<AdminUserDto>builder()
                .success(true)
                .message("Status changed")
                .data(adminUserService.setActive(AdminCaller.require(), userId, request))
                .build());
    }
}
