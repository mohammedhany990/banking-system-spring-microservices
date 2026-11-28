package com.bankingsystem.user.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.bankingsystem.user.dto.CustomerDto;
import com.bankingsystem.user.helper.ApiResponse;

@FeignClient(name = "customer-service")
public interface CustomerClient {

    @PostMapping("/api/v1/customers")
    ApiResponse<CustomerDto> createCustomer(@RequestBody CustomerDto customer);
}
