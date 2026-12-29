package com.bankingsystem.admin.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import com.bankingsystem.admin.dto.AccountApplicationView;
import com.bankingsystem.admin.dto.AccountView;
import com.bankingsystem.admin.dto.DecisionRequest;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.AuditEntryDto;

@FeignClient(name = "account-service", path = "/api/v1/admin/accounts")
public interface AccountAdminClient {

    @GetMapping("/applications")
    ApiResponse<List<AccountApplicationView>> applications(@RequestParam(value = "status", required = false) String status);

    @PostMapping("/applications/{applicationId}/review")
    ApiResponse<AccountApplicationView> startReview(@PathVariable("applicationId") Long applicationId);

    @PostMapping("/applications/{applicationId}/decision")
    ApiResponse<AccountApplicationView> decide(@PathVariable("applicationId") Long applicationId,
            @RequestBody DecisionRequest request);

    @GetMapping("/lookup")
    ApiResponse<AccountView> lookup(@RequestParam("accountNumber") String accountNumber);

    @GetMapping("/customer/{customerId}")
    ApiResponse<List<AccountView>> accountsOfCustomer(@PathVariable("customerId") Long customerId);

    @PostMapping("/customer/{customerId}/freeze")
    ApiResponse<List<AccountView>> freeze(@PathVariable("customerId") Long customerId,
            @RequestBody ReasonOnly reason);

    @PostMapping("/customer/{customerId}/reactivate")
    ApiResponse<List<AccountView>> reactivate(@PathVariable("customerId") Long customerId,
            @RequestBody ReasonOnly reason);

    @GetMapping("/summary")
    ApiResponse<AccountSummary> summary();

    @GetMapping("/audit")
    ApiResponse<PageEnvelope<AuditEntryDto>> audit(@RequestParam("action") String action,
            @RequestParam("actor") String actor, @RequestParam("page") int page,
            @RequestParam("size") int size);

    record ReasonOnly(String reason) {
    }

    record AccountSummary(int totalAccounts, java.math.BigDecimal totalBalance, long pendingOpenings) {
    }

    record PageEnvelope<T>(java.util.List<T> content, long totalElements, int totalPages, int number, int size) {
    }
}
