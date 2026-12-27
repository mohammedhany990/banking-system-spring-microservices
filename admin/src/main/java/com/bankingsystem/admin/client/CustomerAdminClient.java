package com.bankingsystem.admin.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import com.bankingsystem.admin.dto.CustomerStatusRequest;
import com.bankingsystem.admin.dto.CustomerView;
import com.bankingsystem.admin.dto.PageView;
import com.bankingsystem.contract.ApiResponse;

@FeignClient(name = "customer-service", path = "/api/v1/admin/customers")
public interface CustomerAdminClient {

    @GetMapping
    ApiResponse<PageView<CustomerView>> search(@RequestParam("search") String search,
            @RequestParam("page") int page, @RequestParam("size") int size);

    @GetMapping("/{customerId}")
    ApiResponse<CustomerView> find(@PathVariable("customerId") Long customerId);

    @PostMapping("/{customerId}/status")
    ApiResponse<CustomerView> setStatus(@PathVariable("customerId") Long customerId,
            @RequestBody CustomerStatusRequest request);
}
