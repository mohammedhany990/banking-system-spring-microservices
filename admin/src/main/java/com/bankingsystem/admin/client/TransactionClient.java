package com.bankingsystem.admin.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import com.bankingsystem.admin.dto.PageView;
import com.bankingsystem.admin.dto.TransactionView;
import com.bankingsystem.contract.ApiResponse;

@FeignClient(name = "transaction-service", path = "/api/v1/admin/transactions")
public interface TransactionClient {

    @GetMapping("/account/{accountId}")
    ApiResponse<PageView<TransactionView>> recent(@PathVariable("accountId") Long accountId,
            @RequestParam("page") int page, @RequestParam("size") int size);
}
