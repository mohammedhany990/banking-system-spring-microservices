package com.bankingsystem.admin.service;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;

import com.bankingsystem.admin.client.AccountAdminClient;
import com.bankingsystem.admin.client.CustomerAdminClient;
import com.bankingsystem.admin.client.LoanAdminClient;
import com.bankingsystem.admin.dto.CustomerView;
import com.bankingsystem.admin.dto.PageView;
import com.bankingsystem.contract.ApiResponse;

import lombok.RequiredArgsConstructor;

/** The figures the admin overview shows, each read from the service that owns it. */
@Service
@RequiredArgsConstructor
public class AdminOverview {

    private final CustomerAdminClient customerAdminClient;
    private final AccountAdminClient accountAdminClient;
    private final LoanAdminClient loanAdminClient;

    public record Summary(long customers, long pendingAccountRequests, long pendingLoans,
            int totalAccounts, BigDecimal totalBalance) {
    }

    public Summary read() {
        AdminGate.require();
        PageView<CustomerView> customers = data(customerAdminClient.search("", 0, 1));
        AccountAdminClient.AccountSummary accounts = data(accountAdminClient.summary());
        int pendingLoans = data(loanAdminClient.applications("PENDING")).size();
        return new Summary(customers.totalElements(), accounts.pendingOpenings(), pendingLoans,
                accounts.totalAccounts(), accounts.totalBalance());
    }

    private <T> T data(ApiResponse<T> response) {
        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new IllegalStateException("A service answered without the figures");
        }
        return response.getData();
    }
}
