package com.bankingsystem.admin.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import com.bankingsystem.admin.dto.PageView;
import com.bankingsystem.admin.dto.RoleRequest;
import com.bankingsystem.admin.dto.UserStatusRequest;
import com.bankingsystem.admin.dto.UserView;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.AuditEntryDto;

@FeignClient(name = "user-service", path = "/api/v1/admin")
public interface UserAdminClient {

    @GetMapping("/users")
    ApiResponse<PageView<UserView>> users(@RequestParam("search") String search,
            @RequestParam("page") int page, @RequestParam("size") int size);

    @PatchMapping("/users/{userId}/role")
    ApiResponse<UserView> changeRole(@PathVariable("userId") Long userId, @RequestBody RoleRequest request);

    @PatchMapping("/users/{userId}/status")
    ApiResponse<UserView> setStatus(@PathVariable("userId") Long userId, @RequestBody UserStatusRequest request);

    @PatchMapping("/users/by-customer/{customerId}/status")
    ApiResponse<UserView> setStatusByCustomer(@PathVariable("customerId") Long customerId,
            @RequestBody UserStatusRequest request);

    @GetMapping("/audit/entries")
    ApiResponse<PageView<AuditEntryDto>> audit(@RequestParam("eventType") String eventType,
            @RequestParam("actor") String actor, @RequestParam("page") int page,
            @RequestParam("size") int size);

    @PostMapping("/audit/entries")
    ApiResponse<Void> recordAudit(@RequestBody RecordAudit record);

    record RecordAudit(String eventType, String details, String reason, Long subjectCustomerId,
            Long subjectUserId) {
    }
}
