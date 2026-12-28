package com.bankingsystem.notification.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.InternalCall;

/**
 * The customer's own record, read for the one thing an email needs from it: the language the
 * customer reads the bank in. It is the bank's own call, so it presents the bank's credential.
 */
@FeignClient(name = "customer-service", contextId = "customerDirectoryClient")
public interface CustomerDirectoryClient {

    @GetMapping("/api/v1/customers/{id}")
    ApiResponse<CustomerProfile> getCustomerById(@PathVariable("id") Long id,
            @RequestHeader(InternalCall.HEADER) String serviceToken);
}
