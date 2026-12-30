package com.bankingsystem.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bankingsystem.account.client.CustomerClient;
import com.bankingsystem.account.client.NotificationClient;
import com.bankingsystem.account.dto.AccountDto;
import com.bankingsystem.account.entity.Account;
import com.bankingsystem.account.entity.AccountOpeningStatus;
import com.bankingsystem.account.entity.AccountType;
import com.bankingsystem.account.exception.ForbiddenOperationException;
import com.bankingsystem.account.exception.InvalidAccountOperationException;
import com.bankingsystem.account.service.AccountLookupRateLimiter;
import com.bankingsystem.account.helper.AccountMapper;
import com.bankingsystem.account.repository.AccountRepository;
import com.bankingsystem.account.service.AccountService;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.account.dto.CustomerDto;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

/**
 * Who decides that an account is on.
 *
 * The bank freezes an account for its own reasons - a fraud review, a returned cheque, a court
 * order - and the customer must not be able to undo that from their own accounts page. A customer
 * parking their own account is a different thing, and they can bring it back themselves.
 */
class AccountFreezeAccessTest {

    private static final Long CUSTOMER = 41L;

    private AccountRepository repository;
    private CustomerClient customerClient;
    private NotificationClient notificationClient;
    private AccountService service;

    @BeforeEach
    void setUp() {
        repository = mock(AccountRepository.class);
        customerClient = mock(CustomerClient.class);
        notificationClient = mock(NotificationClient.class);
        service = new AccountService(repository, new AccountLookupRateLimiter(20), new AccountMapper(),
                customerClient, notificationClient);
        when(customerClient.getCustomerById(CUSTOMER)).thenReturn(ApiResponse.<CustomerDto>builder().success(true)
                .data(CustomerDto.builder().id(CUSTOMER).username("owner").firstName("Journey")
                        .lastName("Tester").email("journey@example.com").build())
                .build());
        when(notificationClient.createNotification(any())).thenReturn(ApiResponse.<Void>builder().success(true).build());
        when(repository.save(any(Account.class))).thenAnswer(call -> call.getArgument(0));
        CallerContext.set(new AuthenticatedCaller("owner", 7L, CUSTOMER, "CUSTOMER"));
    }

    @AfterEach
    void tearDown() {
        CallerContext.clear();
    }

    @Test
    void aCustomerCannotSwitchBackOnAnAccountTheBankFroze() {
        Account frozen = account(false, "BANK");
        when(repository.findById(1L)).thenReturn(Optional.of(frozen));

        ForbiddenOperationException refused = assertThrows(ForbiddenOperationException.class,
                () -> service.activateAccount(1L));

        assertTrue(refused.getMessage().contains("bank has frozen"), refused.getMessage());
        assertFalse(frozen.isActive());
        assertEquals("BANK", frozen.getDeactivatedBy());
        verify(repository, never()).save(any(Account.class));
    }

    @Test
    void aCustomerCanSwitchBackOnAnAccountTheyParkedThemselves() {
        Account parked = account(false, "CUSTOMER");
        when(repository.findById(2L)).thenReturn(Optional.of(parked));

        AccountDto activated = service.activateAccount(2L);

        assertTrue(activated.isActive());
        assertTrue(parked.isActive());
        assertEquals(null, parked.getDeactivatedBy());
    }

    @Test
    void aCustomerParkingTheirOwnAccountIsRecordedAsTheirDecision() {
        Account open = account(true, null);
        when(repository.findById(3L)).thenReturn(Optional.of(open));

        service.deactivateAccount(3L);

        assertFalse(open.isActive());
        assertEquals("CUSTOMER", open.getDeactivatedBy());
    }

    @Test
    void aCustomerCannotChangeTheProductTheirAccountIs() {
        Account open = account(true, null);
        when(repository.findById(4L)).thenReturn(Optional.of(open));

        InvalidAccountOperationException refused = assertThrows(InvalidAccountOperationException.class,
                () -> service.updateAccount(4L, AccountDto.builder().accountType(AccountType.SAVINGS).build()));

        assertTrue(refused.getMessage().contains("set when it is opened"), refused.getMessage());
        assertEquals(AccountType.CURRENT, open.getAccountType());
    }

    private Account account(boolean active, String deactivatedBy) {
        return Account.builder()
                .id(1L)
                .customerId(CUSTOMER)
                .accountNumber("202600000041")
                .balance(new BigDecimal("100.00"))
                .accountType(AccountType.CURRENT)
                .openingStatus(AccountOpeningStatus.OPEN)
                .active(active)
                .deactivatedBy(deactivatedBy)
                .build();
    }
}
