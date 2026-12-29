package com.bankingsystem.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.bankingsystem.account.client.CustomerClient;
import com.bankingsystem.account.client.NotificationClient;
import com.bankingsystem.account.dto.AccountApplicationDto;
import com.bankingsystem.account.dto.AccountApplicationRequest;
import com.bankingsystem.account.entity.Account;
import com.bankingsystem.account.entity.AccountApplication;
import com.bankingsystem.account.entity.AccountApplicationStatus;
import com.bankingsystem.account.entity.AccountOpeningStatus;
import com.bankingsystem.account.entity.AccountType;
import com.bankingsystem.account.exception.AccountApplicationInvalidException;
import com.bankingsystem.account.exception.AccountApplicationNotApprovedException;
import com.bankingsystem.account.exception.AccountApplicationReasonRequiredException;
import com.bankingsystem.account.exception.AccountApplicationStateException;
import com.bankingsystem.account.helper.AccountMapper;
import com.bankingsystem.account.repository.AccountApplicationRepository;
import com.bankingsystem.account.repository.AccountRepository;
import com.bankingsystem.account.service.AccountApplicationService;
import com.bankingsystem.account.service.AccountAuditTrail;
import com.bankingsystem.account.service.AccountNumberAllocator;
import com.bankingsystem.account.service.AccountNumberGenerator;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

class AccountApplicationFlowTest {

    private static final String NATIONAL_ID = "29001011234567";
    private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 1, 1);
    private static final String ACCOUNT_NUMBER = "202612345678901";

    private final AccountApplicationRepository applications = mock(AccountApplicationRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final AccountNumberAllocator allocator = mock(AccountNumberAllocator.class);
    private final AccountNumberGenerator generator = mock(AccountNumberGenerator.class);
    private final AccountAuditTrail auditTrail = mock(AccountAuditTrail.class);
    private final CustomerClient customerClient = mock(CustomerClient.class);
    private final NotificationClient notificationClient = mock(NotificationClient.class);

    private final AccountApplicationService service = new AccountApplicationService(applications, accounts, allocator,
            generator, new AccountMapper(), auditTrail, customerClient, notificationClient);

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
    }

    @Test
    void anApplicationWaitsForTheBankAndOpensNothing() {
        asCustomer();
        when(applications.saveAndFlush(any())).thenAnswer(call -> {
            AccountApplication saved = call.getArgument(0);
            saved.setId(5L);
            return saved;
        });

        AccountApplicationDto answer = service.submit(request(NATIONAL_ID, BIRTH_DATE));

        assertEquals("SUBMITTED", answer.getStatus());
        assertNull(answer.getAccountNumber());
        verify(accounts, never()).saveAndFlush(any());
        verify(auditTrail).record(null, 7L, "ACCOUNT_APPLICATION_SUBMITTED", "Applied for a SAVINGS account",
                "account_application_submitted", "SAVINGS", null);
    }

    @Test
    void aDateOfBirthThatTheNationalIdDoesNotCarryIsRefused() {
        asCustomer();
        assertThrows(AccountApplicationInvalidException.class,
                () -> service.submit(request(NATIONAL_ID, LocalDate.of(1995, 4, 4))));
        verify(applications, never()).saveAndFlush(any());
    }

    @Test
    void approvingOpensTheAccountWithItsNumber() {
        asAdmin();
        AccountApplication waiting = waiting(AccountApplicationStatus.IN_REVIEW);
        when(applications.findByIdForUpdate(5L)).thenReturn(Optional.of(waiting));
        when(applications.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(allocator.allocate(AccountType.SAVINGS)).thenReturn(ACCOUNT_NUMBER);
        when(generator.ibanFor(ACCOUNT_NUMBER)).thenReturn("EG3800010001202612345678901");
        when(accounts.saveAndFlush(any())).thenAnswer(call -> {
            Account account = call.getArgument(0);
            account.setId(42L);
            return account;
        });

        AccountApplicationDto answer = service.decide(5L, true, "Documents checked at the branch");

        org.mockito.InOrder order = org.mockito.Mockito.inOrder(applications, accounts);
        order.verify(applications).saveAndFlush(waiting);
        order.verify(accounts).saveAndFlush(org.mockito.ArgumentMatchers.any());

        assertEquals("APPROVED", answer.getStatus());
        assertEquals(ACCOUNT_NUMBER, answer.getAccountNumber());
        assertEquals(42L, answer.getAccountId());
        assertEquals("operator.sara", answer.getReviewedBy());
        verify(accounts).saveAndFlush(org.mockito.ArgumentMatchers.argThat((Account account) ->
                account.getOpeningStatus() == AccountOpeningStatus.OPEN
                        && account.isActive()
                        && account.getBalance().compareTo(BigDecimal.ZERO) == 0
                        && account.getCustomerId().equals(7L)));
        verify(auditTrail).record(42L, 7L, "ACCOUNT_APPLICATION_APPROVED",
                "Approved the SAVINGS account application and opened account " + ACCOUNT_NUMBER,
                "account_application_approved", "SAVINGS", "Documents checked at the branch");
    }

    @Test
    void aRejectionNeedsAReasonAndTellsIt() {
        asAdmin();
        AccountApplication waiting = waiting(AccountApplicationStatus.SUBMITTED);
        when(applications.findByIdForUpdate(5L)).thenReturn(Optional.of(waiting));
        when(applications.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        assertThrows(AccountApplicationReasonRequiredException.class, () -> service.decide(5L, false, "   "));

        AccountApplicationDto answer = service.decide(5L, false, "The national ID copy is not legible");

        assertEquals("REJECTED", answer.getStatus());
        assertEquals("The national ID copy is not legible", answer.getDecisionReason());
        assertNull(answer.getAccountNumber());
        verify(accounts, never()).saveAndFlush(any());
        verify(auditTrail).record(null, 7L, "ACCOUNT_APPLICATION_REJECTED",
                "Rejected the SAVINGS account application",
                "account_application_rejected", "SAVINGS", "The national ID copy is not legible");
    }

    @Test
    void aDecisionIsMadeOnce() {
        asAdmin();
        AccountApplication decided = waiting(AccountApplicationStatus.APPROVED);
        when(applications.findByIdForUpdate(5L)).thenReturn(Optional.of(decided));

        assertThrows(AccountApplicationStateException.class, () -> service.decide(5L, false, "too late"));
        verify(accounts, never()).saveAndFlush(any());
    }

    @Test
    void theCreationPathRefusesAnApplicationTheBankHasNotApproved() {
        asAdmin();
        AccountApplication waiting = waiting(AccountApplicationStatus.SUBMITTED);
        when(applications.findByIdForUpdate(5L)).thenReturn(Optional.of(waiting));

        assertThrows(AccountApplicationNotApprovedException.class, () -> service.openFromApprovedApplication(5L));
        verify(accounts, never()).saveAndFlush(any());
    }

    private AccountApplication waiting(AccountApplicationStatus status) {
        return AccountApplication.builder()
                .id(5L)
                .customerId(7L)
                .fullName("Mona Adel")
                .nationalId(NATIONAL_ID)
                .dateOfBirth(BIRTH_DATE)
                .address("12 Nile Street")
                .city("Cairo")
                .contactPhone("01000000000")
                .contactEmail("mona@example.com")
                .accountType(AccountType.SAVINGS)
                .status(status)
                .submittedAt(Instant.now())
                .build();
    }

    private AccountApplicationRequest request(String nationalId, LocalDate birthDate) {
        return AccountApplicationRequest.builder()
                .fullName("Mona Adel")
                .nationalId(nationalId)
                .dateOfBirth(birthDate)
                .address("12 Nile Street")
                .city("Cairo")
                .contactPhone("01000000000")
                .contactEmail("mona@example.com")
                .accountType(AccountType.SAVINGS)
                .build();
    }

    private void asCustomer() {
        CallerContext.set(new AuthenticatedCaller("mona", 11L, 7L, "CUSTOMER"));
    }

    private void asAdmin() {
        CallerContext.set(new AuthenticatedCaller("operator.sara", 1L, null, "ADMIN"));
    }
}
