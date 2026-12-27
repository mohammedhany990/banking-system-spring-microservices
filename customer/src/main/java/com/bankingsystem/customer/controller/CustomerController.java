package com.bankingsystem.customer.controller;

import java.util.List;

import com.bankingsystem.customer.service.CustomerService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.customer.dto.CustomerDto;
import com.bankingsystem.customer.dto.UpdateLanguageRequest;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.InternalCall;
import com.bankingsystem.security.InternalCallToken;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/customers")
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;
    private final InternalCallToken internalCallToken;

    @PostMapping
    public ResponseEntity<ApiResponse<CustomerDto>> createCustomer(@RequestBody CustomerDto customerDto) {
        CustomerDto createdCustomer = customerService.createCustomer(customerDto);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.<CustomerDto>builder()
                        .success(true)
                        .message("Customer created successfully")
                        .data(createdCustomer)
                        .build());
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<CustomerDto>>> getAllCustomers() {
        List<CustomerDto> customers = customerService.getAllCustomers();
        return ResponseEntity.ok(ApiResponse.<List<CustomerDto>>builder()
                .success(true)
                .message("Customers retrieved successfully")
                .data(customers)
                .build());
    }

    /**
     * One customer's record. A customer reads their own; the bank reads any, when it presents its
     * own credential, which is how a transfer tells the receiving customer their money arrived.
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<CustomerDto>> getCustomerById(@PathVariable Long id,
            @RequestHeader(value = InternalCall.HEADER, required = false) String serviceToken) {
        CustomerDto customer = customerService.getCustomerById(id, internalCallToken.matches(serviceToken));
        return ResponseEntity.ok(ApiResponse.<CustomerDto>builder()
                .success(true)
                .message("Customer retrieved successfully")
                .data(customer)
                .build());
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<CustomerDto>> updateCustomer(@PathVariable Long id,
            @RequestBody CustomerDto customerDto) {
        CustomerDto updatedCustomer = customerService.updateCustomer(id, customerDto);
        return ResponseEntity.ok(ApiResponse.<CustomerDto>builder()
                .success(true)
                .message("Customer updated successfully")
                .data(updatedCustomer)
                .build());
    }

    /**
     * The language the bank writes to this customer in. The app calls this when the reader switches
     * language, so the next email arrives in the one they chose.
     */
    @PutMapping("/{id}/language")
    public ResponseEntity<ApiResponse<CustomerDto>> updateLanguage(@PathVariable Long id,
            @Valid @RequestBody UpdateLanguageRequest request) {
        CustomerDto customer = customerService.updateLanguage(id, request.getLanguage());
        return ResponseEntity.ok(ApiResponse.<CustomerDto>builder()
                .success(true)
                .message("Language updated successfully")
                .data(customer)
                .build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteCustomer(@PathVariable Long id) {
        customerService.deleteCustomer(id);
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Customer deleted successfully")
                .data(null)
                .build());
    }

    @GetMapping("/username/{username}")
    public ResponseEntity<ApiResponse<CustomerDto>> getCustomerByUsername(@PathVariable String username) {
        CustomerDto customer = customerService.getCustomerByUsername(username);
        return ResponseEntity.ok(ApiResponse.<CustomerDto>builder()
                .success(true)
                .message("Customer retrieved successfully")
                .data(customer)
                .build());
    }
}