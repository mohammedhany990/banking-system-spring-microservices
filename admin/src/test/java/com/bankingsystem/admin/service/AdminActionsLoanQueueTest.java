package com.bankingsystem.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bankingsystem.admin.client.AccountAdminClient;
import com.bankingsystem.admin.client.CustomerAdminClient;
import com.bankingsystem.admin.client.LoanAdminClient;
import com.bankingsystem.admin.client.TellerClient;
import com.bankingsystem.admin.client.UserAdminClient;
import com.bankingsystem.admin.dto.CustomerView;
import com.bankingsystem.admin.dto.LoanApplicationView;
import com.bankingsystem.admin.dto.LoanView;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

class AdminActionsLoanQueueTest {

    private final CustomerAdminClient customerAdminClient = mock(CustomerAdminClient.class);
    private final AccountAdminClient accountAdminClient = mock(AccountAdminClient.class);
    private final LoanAdminClient loanAdminClient = mock(LoanAdminClient.class);
    private final UserAdminClient userAdminClient = mock(UserAdminClient.class);
    private final TellerClient tellerClient = mock(TellerClient.class);
    private final AdminActions adminActions = new AdminActions(customerAdminClient, accountAdminClient,
            loanAdminClient, userAdminClient, tellerClient);

    @BeforeEach
    void setAdminCaller() {
        CallerContext.set(new AuthenticatedCaller("admin@admin.com", 1L, null, "ADMIN"));
    }

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
    }

    @Test
    void loanQueueIncludesCustomerNamesAndOnlyReadsEachCustomerOnce() {
        LoanView first = loan(41L, 7L, "REJECTED", null);
        LoanView second = loan(42L, 7L, "REJECTED", "Debt-to-income ratio exceeds the bank limit");
        when(loanAdminClient.applications("REJECTED")).thenReturn(ApiResponse.<List<LoanView>>builder()
                .success(true)
                .data(List.of(first, second))
                .build());
        when(customerAdminClient.find(7L)).thenReturn(ApiResponse.<CustomerView>builder()
                .success(true)
                .data(new CustomerView(7L, "Omar", "Khaled Hassan", "omar@example.com",
                        "omar@example.com", null, null, true, "ACTIVE", null))
                .build());

        List<LoanApplicationView> result = adminActions.loans("REJECTED");

        assertEquals(2, result.size());
        assertEquals("Omar Khaled Hassan", result.get(0).customerName());
        assertEquals("Omar Khaled Hassan", result.get(1).customerName());
        assertEquals(new BigDecimal("40000.00"), result.get(0).amount());
        assertEquals(12, result.get(0).termInMonths());
        assertEquals(21.75, result.get(0).interestRate(), 0.001);
        assertEquals("Debt-to-income ratio exceeds the bank limit", result.get(1).rejectionReason());
        verify(customerAdminClient, times(1)).find(7L);
    }

    private LoanView loan(Long id, Long customerId, String status, String rejectionReason) {
        return new LoanView(id, customerId, 18L, new BigDecimal("40000.00"), 12, 21.75,
                status, rejectionReason, LocalDate.of(2026, 12, 31), LocalDate.of(2028, 12, 31));
    }
}
