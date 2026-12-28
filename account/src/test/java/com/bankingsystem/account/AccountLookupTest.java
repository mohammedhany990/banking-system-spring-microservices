package com.bankingsystem.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.bankingsystem.account.client.CustomerClient;
import com.bankingsystem.account.client.NotificationClient;
import com.bankingsystem.account.dto.AccountDto;
import com.bankingsystem.account.dto.AccountResolutionDto;
import com.bankingsystem.account.dto.CustomerDto;
import com.bankingsystem.account.entity.Account;
import com.bankingsystem.account.entity.AccountType;
import com.bankingsystem.account.exception.AccountNotFoundException;
import com.bankingsystem.account.exception.AuthenticationRequiredException;
import com.bankingsystem.account.exception.TooManyLookupsException;
import com.bankingsystem.account.helper.AccountMapper;
import com.bankingsystem.account.repository.AccountRepository;
import com.bankingsystem.account.service.AccountLookupRateLimiter;
import com.bankingsystem.account.service.AccountNumberAllocator;
import com.bankingsystem.account.service.AccountNumberGenerator;
import com.bankingsystem.account.service.AccountService;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

/**
 * The two lookups an account number has: the one a payer makes, which is signed in, masked and
 * rate limited, and the one the bank's own services make, which returns the account itself.
 */
class AccountLookupTest {

    private static final String NUMBER = "20491827364550218";

    private final AccountRepository repository = mock(AccountRepository.class);
    private final CustomerClient customerClient = mock(CustomerClient.class);
    private final NotificationClient notificationClient = mock(NotificationClient.class);

    private AccountService service(int lookupsPerMinute) {
        return new AccountService(repository,
                new AccountNumberAllocator(repository, new AccountNumberGenerator()),
                new AccountNumberGenerator(),
                new AccountLookupRateLimiter(lookupsPerMinute),
                new AccountMapper(),
                customerClient,
                notificationClient);
    }

    private void accountExists() {
        Account account = Account.builder()
                .id(41L)
                .customerId(7L)
                .accountNumber(NUMBER)
                .iban("EG380001000120491827364550218")
                .balance(new BigDecimal("250.00"))
                .accountType(AccountType.CURRENT)
                .active(true)
                .build();
        when(repository.findByAccountNumberOrLegacyAccountNumber(NUMBER, NUMBER)).thenReturn(List.of(account));
        when(customerClient.getCustomerById(anyLong())).thenReturn(ApiResponse.<CustomerDto>builder()
                .success(true)
                .data(CustomerDto.builder().id(7L).firstName("Mohammed").lastName("Hany")
                        .username("mohammed").email("m@example.com").active(true).build())
                .build());
    }

    private void signedIn() {
        CallerContext.set(new AuthenticatedCaller("mohammed", 3L, 7L, "CUSTOMER"));
    }

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
    }

    @Test
    void signedOutLookupIsRefusedBeforeAnythingIsRead() {
        accountExists();
        AuthenticationRequiredException refusal = assertThrows(AuthenticationRequiredException.class,
                () -> service(20).resolveAccount(NUMBER));
        assertEquals(HttpStatus.UNAUTHORIZED, refusal.getStatus());
        assertEquals("AUTHENTICATION_REQUIRED", refusal.getCode());
    }

    @Test
    void signedInLookupAnswersWithAMaskedNameAndTheLastFourDigits() {
        accountExists();
        signedIn();
        AccountResolutionDto resolved = service(20).resolveAccount(NUMBER);
        assertEquals("M******* H***", resolved.getMaskedName());
        assertEquals("0218", resolved.getLastFour());
        assertTrue(resolved.isActive());
    }

    @Test
    void theLookupCanCarryNothingElse() {
        Set<String> fields = Arrays.stream(AccountResolutionDto.class.getDeclaredFields())
                .map(java.lang.reflect.Field::getName).collect(Collectors.toSet());
        assertEquals(Set.of("maskedName", "lastFour", "active"), fields,
                "a payer's lookup must not carry the account number, the IBAN, the balance or the holder");
    }

    @Test
    void oneCallerCannotWalkTheNumbers() {
        accountExists();
        signedIn();
        AccountService service = service(3);
        service.resolveAccount(NUMBER);
        service.resolveAccount(NUMBER);
        service.resolveAccount(NUMBER);
        TooManyLookupsException refusal = assertThrows(TooManyLookupsException.class,
                () -> service.resolveAccount(NUMBER));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, refusal.getStatus());
        assertEquals("TOO_MANY_LOOKUPS", refusal.getCode());
    }

    @Test
    void theCeilingIsCountedPerCaller() {
        accountExists();
        signedIn();
        AccountService service = service(1);
        service.resolveAccount(NUMBER);
        CallerContext.set(new AuthenticatedCaller("someone-else", 4L, 8L, "CUSTOMER"));
        AccountResolutionDto other = service.resolveAccount(NUMBER);
        assertNotNull(other.getLastFour());
    }

    @Test
    void theBanksOwnLookupReturnsTheAccountItself() {
        accountExists();
        AccountDto account = service(20).resolveAccountForInternalUse(NUMBER);
        assertEquals(41L, account.getId());
        assertEquals(7L, account.getCustomerId());
        assertEquals(NUMBER, account.getAccountNumber());
        assertEquals("EG380001000120491827364550218", account.getIban());
        assertTrue(account.isActive());
    }

    @Test
    void anUnknownNumberIsNotFound() {
        signedIn();
        assertThrows(AccountNotFoundException.class, () -> service(20).resolveAccount("20999999999999999"));
    }

    @Test
    void aLegacyNumberStillResolves() {
        Account account = Account.builder()
                .id(52L).customerId(9L).accountNumber("10111213141516177")
                .legacyAccountNumber("202600000001").balance(BigDecimal.ZERO)
                .accountType(AccountType.SAVINGS).active(true).build();
        when(repository.findByAccountNumberOrLegacyAccountNumber("202600000001", "202600000001"))
                .thenReturn(List.of(account));
        signedIn();
        AccountResolutionDto resolved = service(20).resolveAccount("202600000001");
        assertEquals("6177", resolved.getLastFour());
        assertNull(resolved.getMaskedName());
    }
}
