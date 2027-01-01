package com.bankingsystem.admin.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import com.bankingsystem.admin.client.AccountAdminClient;
import com.bankingsystem.admin.client.CustomerAdminClient;
import com.bankingsystem.admin.client.LoanAdminClient;
import com.bankingsystem.admin.client.TellerClient;
import com.bankingsystem.admin.client.UserAdminClient;
import com.bankingsystem.admin.dto.AccountApplicationView;
import com.bankingsystem.admin.dto.AccountView;
import com.bankingsystem.admin.dto.CustomerStatusRequest;
import com.bankingsystem.admin.dto.CustomerView;
import com.bankingsystem.admin.dto.DecisionRequest;
import com.bankingsystem.admin.dto.LoanApplicationView;
import com.bankingsystem.admin.dto.LoanView;
import com.bankingsystem.admin.dto.RoleRequest;
import com.bankingsystem.admin.dto.TellerDepositRequest;
import com.bankingsystem.admin.dto.TellerDepositView;
import com.bankingsystem.admin.dto.TellerReversalRequest;
import com.bankingsystem.admin.dto.TellerWithdrawalRequest;
import com.bankingsystem.admin.dto.TellerWithdrawalView;
import com.bankingsystem.admin.dto.UserStatusRequest;
import com.bankingsystem.admin.dto.UserView;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.AuthenticatedCaller;

import lombok.RequiredArgsConstructor;

/**
 * Every action an administrator takes, in one place, so that each one does the same three things:
 * the owning service makes the change, the admin service records who did it and why in the audit
 * log, and the answer comes back from the service that owns the row.
 *
 * Freezing or suspending a customer also moves the accounts and the sign-in together, because a
 * freeze that leaves the app open, or a suspension that leaves the money moving, is not a freeze.
 */
@Service
@RequiredArgsConstructor
public class AdminActions {

    private static final String FROZEN = "FROZEN";
    private static final String SUSPENDED = "SUSPENDED";

    private final CustomerAdminClient customerAdminClient;
    private final AccountAdminClient accountAdminClient;
    private final LoanAdminClient loanAdminClient;
    private final UserAdminClient userAdminClient;
    private final TellerClient tellerClient;

    public CustomerView setCustomerStatus(Long customerId, CustomerStatusRequest request) {
        AuthenticatedCaller actor = AdminGate.require();
        CustomerView customer = data(customerAdminClient.setStatus(customerId, request));
        boolean blocked = FROZEN.equals(request.status()) || SUSPENDED.equals(request.status());

        if (blocked) {
            data(accountAdminClient.freeze(customerId, new AccountAdminClient.ReasonOnly(request.reason())));
        } else {
            data(accountAdminClient.reactivate(customerId, new AccountAdminClient.ReasonOnly(request.reason())));
        }
        // Suspending stops the customer signing in, reactivating lets them back. A freeze leaves
        // the sign-in alone on purpose: they can still read their accounts, they just cannot move
        // money. Touching the sign-in here would record a reactivation nobody asked for.
        if (!FROZEN.equals(request.status())) {
            data(userAdminClient.setStatusByCustomer(customerId,
                    new UserStatusRequest(!SUSPENDED.equals(request.status()), request.reason())));
        }

        record(actor, blocked ? (SUSPENDED.equals(request.status()) ? "CUSTOMER_SUSPENDED" : "CUSTOMER_FROZEN")
                        : "CUSTOMER_REACTIVATED",
                customer.username() + " set to " + request.status(), request.reason(), customerId, null);
        return customer;
    }

    public AccountApplicationView startAccountApplicationReview(Long applicationId) {
        AdminGate.require();
        return data(accountAdminClient.startReview(applicationId));
    }

    public AccountApplicationView decideAccountApplication(Long applicationId, DecisionRequest request) {
        AdminGate.require();
        if (Boolean.FALSE.equals(request.approved()) && (request.reason() == null || request.reason().isBlank())) {
            throw new IllegalArgumentException("A rejection needs a reason, because the customer is told it.");
        }
        return data(accountAdminClient.decide(applicationId, request));
    }

    public LoanView decideLoan(Long loanId, DecisionRequest request) {
        AuthenticatedCaller actor = AdminGate.require();
        // The loan service records this action itself; a second entry here would duplicate it.
        return data(loanAdminClient.decide(loanId, request));
    }

    public UserView changeRole(Long userId, RoleRequest request) {
        AuthenticatedCaller actor = AdminGate.require();
        UserView user = data(userAdminClient.changeRole(userId, request));
        record(actor, "ROLE_CHANGED", user.username() + " is now " + user.role(), request.reason(),
                user.customerId(), userId);
        return user;
    }

    public UserView setUserActive(Long userId, UserStatusRequest request) {
        AuthenticatedCaller actor = AdminGate.require();
        UserView user = data(userAdminClient.setStatus(userId, request));
        record(actor, Boolean.TRUE.equals(request.active()) ? "USER_REACTIVATED" : "USER_SUSPENDED",
                user.username() + (Boolean.TRUE.equals(request.active()) ? " reactivated" : " suspended"),
                request.reason(), user.customerId(), userId);
        return user;
    }

    public TellerDepositView postTellerDeposit(TellerDepositRequest request, String idempotencyKey) {
        AuthenticatedCaller actor = AdminGate.require();
        TellerDepositView posted = data(tellerClient.deposit(request, idempotencyKey));
        record(actor, "TELLER_DEPOSIT_POSTED",
                posted.amount() + " paid into account " + posted.accountNumber() + " from "
                        + posted.source() + ", reference " + posted.reference(),
                request.narration(), posted.customerId(), null);
        return posted;
    }

    public TellerWithdrawalView postTellerWithdrawal(TellerWithdrawalRequest request, String idempotencyKey) {
        AuthenticatedCaller actor = AdminGate.require();
        TellerWithdrawalView posted = data(tellerClient.withdraw(request, idempotencyKey));
        record(actor, "TELLER_WITHDRAWAL_POSTED",
                posted.amount() + " withdrawn from account " + posted.accountNumber()
                        + ", reference " + posted.reference(),
                request == null ? null : request.narration(), posted.customerId(), null);
        return posted;
    }

    public TellerDepositView reverseTellerDeposit(Long transactionId, TellerReversalRequest request) {
        AuthenticatedCaller actor = AdminGate.require();
        TellerDepositView reversed = data(tellerClient.reverse(transactionId, request));
        record(actor, "TELLER_DEPOSIT_REVERSED",
                "Deposit " + transactionId + " on account " + reversed.accountNumber() + " was reversed",
                request.reason(), reversed.customerId(), null);
        return reversed;
    }

    public List<LoanApplicationView> loans(String status) {
        AdminGate.require();
        List<LoanView> loans = data(loanAdminClient.applications(
                status == null || status.isBlank() ? "PENDING" : status));
        Map<Long, String> customerNames = new HashMap<>();
        for (LoanView loan : loans) {
            customerNames.computeIfAbsent(loan.customerId(), this::customerName);
        }
        return loans.stream()
                .map(loan -> new LoanApplicationView(loan.id(), loan.customerId(), loan.accountId(), loan.amount(),
                        loan.termInMonths(), loan.interestRate(), loan.status(), loan.rejectionReason(), loan.createdAt(),
                        loan.dueDate(), customerNames.get(loan.customerId())))
                .toList();
    }

    private String customerName(Long customerId) {
        CustomerView customer = data(customerAdminClient.find(customerId));
        String name = Stream.of(customer.firstName(), customer.lastName())
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(" "));
        if (!name.isBlank()) {
            return name;
        }
        if (customer.username() != null && !customer.username().isBlank()) {
            return customer.username();
        }
        if (customer.email() != null && !customer.email().isBlank()) {
            return customer.email();
        }
        throw new IllegalStateException("Customer name is unavailable");
    }

    private void record(AuthenticatedCaller actor, String eventType, String details, String reason,
            Long subjectCustomerId, Long subjectUserId) {
        data(userAdminClient.recordAudit(new UserAdminClient.RecordAudit(
                eventType, details, reason, subjectCustomerId, subjectUserId)));
    }

    private <T> T data(ApiResponse<T> response) {
        if (response == null || !response.isSuccess()) {
            throw new IllegalStateException("A service refused the change");
        }
        return response.getData();
    }
}
