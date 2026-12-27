package com.bankingsystem.admin.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import com.bankingsystem.admin.dto.DecisionRequest;
import com.bankingsystem.admin.dto.LoanView;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.AuditEntryDto;

@FeignClient(name = "loan-service", path = "/api/v1/admin/loans")
public interface LoanAdminClient {

    @GetMapping
    ApiResponse<List<LoanView>> applications(@RequestParam("status") String status);

    @GetMapping("/customer/{customerId}")
    ApiResponse<List<LoanView>> ofCustomer(@PathVariable("customerId") Long customerId);

    @PostMapping("/{loanId}/decision")
    ApiResponse<LoanView> decide(@PathVariable("loanId") Long loanId, @RequestBody DecisionRequest request);

    @GetMapping("/audit")
    ApiResponse<AccountAdminClient.PageEnvelope<AuditEntryDto>> audit(@RequestParam("action") String action,
            @RequestParam("actor") String actor, @RequestParam("page") int page,
            @RequestParam("size") int size);
}
