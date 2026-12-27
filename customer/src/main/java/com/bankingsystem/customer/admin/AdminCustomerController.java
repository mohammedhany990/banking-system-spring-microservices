package com.bankingsystem.customer.admin;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.customer.dto.CustomerDto;
import com.bankingsystem.customer.dto.CustomerStatusRequest;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Finding a customer and changing where the bank stands on them, for an administrator only. */
@RestController
@RequestMapping("/api/v1/admin/customers")
@RequiredArgsConstructor
public class AdminCustomerController {

    private final AdminCustomerService adminCustomerService;

    @GetMapping
    public ResponseEntity<ApiResponse<Page<CustomerDto>>> search(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        AdminCaller.require();
        return ResponseEntity.ok(ApiResponse.<Page<CustomerDto>>builder()
                .success(true)
                .message("Customers")
                .data(adminCustomerService.search(search, page, size))
                .build());
    }

    @GetMapping("/{customerId}")
    public ResponseEntity<ApiResponse<CustomerDto>> find(@PathVariable Long customerId) {
        AdminCaller.require();
        return ResponseEntity.ok(ApiResponse.<CustomerDto>builder()
                .success(true)
                .message("Customer")
                .data(adminCustomerService.find(customerId))
                .build());
    }

    @PostMapping("/{customerId}/status")
    public ResponseEntity<ApiResponse<CustomerDto>> setStatus(@PathVariable Long customerId,
            @Valid @RequestBody CustomerStatusRequest request) {
        AdminCaller.require();
        return ResponseEntity.ok(ApiResponse.<CustomerDto>builder()
                .success(true)
                .message("Status changed")
                .data(adminCustomerService.setStatus(customerId, request))
                .build());
    }
}
