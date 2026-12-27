package com.bankingsystem.admin.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.admin.client.UserAdminClient;
import com.bankingsystem.admin.dto.PageView;
import com.bankingsystem.admin.dto.RoleRequest;
import com.bankingsystem.admin.dto.UserStatusRequest;
import com.bankingsystem.admin.dto.UserView;
import com.bankingsystem.admin.service.AdminActions;
import com.bankingsystem.admin.service.AdminGate;
import com.bankingsystem.contract.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final UserAdminClient userAdminClient;
    private final AdminActions adminActions;

    @GetMapping
    public ResponseEntity<ApiResponse<PageView<UserView>>> search(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AdminGate.require();
        ApiResponse<PageView<UserView>> answer = userAdminClient.users(search == null ? "" : search, page, size);
        return ResponseEntity.ok(ApiResponse.<PageView<UserView>>builder()
                .success(true)
                .message("Users")
                .data(answer.getData())
                .build());
    }

    @PatchMapping("/{userId}/role")
    public ResponseEntity<ApiResponse<UserView>> changeRole(@PathVariable Long userId,
            @Valid @RequestBody RoleRequest request) {
        return ResponseEntity.ok(ApiResponse.<UserView>builder()
                .success(true)
                .message("Role changed")
                .data(adminActions.changeRole(userId, request))
                .build());
    }

    @PatchMapping("/{userId}/status")
    public ResponseEntity<ApiResponse<UserView>> setStatus(@PathVariable Long userId,
            @Valid @RequestBody UserStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.<UserView>builder()
                .success(true)
                .message("Status changed")
                .data(adminActions.setUserActive(userId, request))
                .build());
    }
}
