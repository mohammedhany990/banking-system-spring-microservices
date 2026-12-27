package com.bankingsystem.admin.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.admin.client.CustomerAdminClient;
import com.bankingsystem.admin.dto.CustomerStatusRequest;
import com.bankingsystem.admin.dto.CustomerView;
import com.bankingsystem.admin.dto.PageView;
import com.bankingsystem.admin.service.AdminActions;
import com.bankingsystem.admin.service.AdminGate;
import com.bankingsystem.admin.service.CustomerFile;
import com.bankingsystem.contract.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/customers")
@RequiredArgsConstructor
public class AdminCustomerController {

    private final CustomerAdminClient customerAdminClient;
    private final CustomerFile customerFile;
    private final AdminActions adminActions;

    @GetMapping
    public ResponseEntity<ApiResponse<PageView<CustomerView>>> search(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AdminGate.require();
        ApiResponse<PageView<CustomerView>> answer = customerAdminClient.search(
                search == null ? "" : search, page, size);
        return ResponseEntity.ok(ApiResponse.<PageView<CustomerView>>builder()
                .success(true)
                .message("Customers")
                .data(answer.getData())
                .build());
    }

    @GetMapping("/{customerId}/file")
    public ResponseEntity<ApiResponse<CustomerFile.File>> file(@PathVariable Long customerId) {
        return ResponseEntity.ok(ApiResponse.<CustomerFile.File>builder()
                .success(true)
                .message("Customer file")
                .data(customerFile.of(customerId))
                .build());
    }

    @PostMapping("/{customerId}/status")
    public ResponseEntity<ApiResponse<CustomerView>> setStatus(@PathVariable Long customerId,
            @Valid @RequestBody CustomerStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.<CustomerView>builder()
                .success(true)
                .message("Status changed")
                .data(adminActions.setCustomerStatus(customerId, request))
                .build());
    }
}
