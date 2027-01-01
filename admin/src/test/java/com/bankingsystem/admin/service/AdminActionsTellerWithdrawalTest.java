package com.bankingsystem.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bankingsystem.admin.client.AccountAdminClient;
import com.bankingsystem.admin.client.CustomerAdminClient;
import com.bankingsystem.admin.client.LoanAdminClient;
import com.bankingsystem.admin.client.TellerClient;
import com.bankingsystem.admin.client.UserAdminClient;
import com.bankingsystem.admin.dto.TellerWithdrawalRequest;
import com.bankingsystem.admin.dto.TellerWithdrawalView;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

class AdminActionsTellerWithdrawalTest {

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
    void tellerWithdrawalIsPostedThroughTheOperationsApiAndAudited() {
        TellerWithdrawalRequest request = new TellerWithdrawalRequest(29L, new BigDecimal("25.00"),
                "BR-29", "Customer cash payout");
        TellerWithdrawalView posted = new TellerWithdrawalView("91", 29L, "****0914", 14L,
                new BigDecimal("25.00"), "BR-29", "Customer cash payout", "teller", "COMPLETED",
                LocalDateTime.of(2027, 1, 1, 13, 0), "LE-91", new BigDecimal("75.00"), "Withdrawal posted");
        when(tellerClient.withdraw(request, "withdrawal-key"))
                .thenReturn(ApiResponse.<TellerWithdrawalView>builder().success(true).data(posted).build());
        when(userAdminClient.recordAudit(any()))
                .thenReturn(ApiResponse.<Void>builder().success(true).build());

        TellerWithdrawalView result = adminActions.postTellerWithdrawal(request, "withdrawal-key");

        assertEquals(posted, result);
        verify(tellerClient).withdraw(request, "withdrawal-key");
        verify(userAdminClient).recordAudit(eq(new UserAdminClient.RecordAudit("TELLER_WITHDRAWAL_POSTED",
                "25.00 withdrawn from account ****0914, reference BR-29", "Customer cash payout", 14L, null)));
    }
}
