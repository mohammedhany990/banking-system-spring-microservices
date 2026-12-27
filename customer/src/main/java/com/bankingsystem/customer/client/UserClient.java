package com.bankingsystem.customer.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.customer.dto.UpdateSignInAddressRequest;

@FeignClient(name = "user-service")
public interface UserClient {

    @PutMapping("/api/v1/internal/customers/{customerId}/email")
    ApiResponse<Void> updateSignInAddress(@PathVariable("customerId") Long customerId,
            @RequestBody UpdateSignInAddressRequest request);
}
