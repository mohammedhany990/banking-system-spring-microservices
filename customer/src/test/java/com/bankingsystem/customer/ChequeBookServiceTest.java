package com.bankingsystem.customer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.customer.client.AccountClient;
import com.bankingsystem.customer.dto.AccountDto;
import com.bankingsystem.customer.dto.ChequeBookRequestDto;
import com.bankingsystem.customer.dto.CreateChequeBookRequest;
import com.bankingsystem.customer.entity.ChequeBookRequest;
import com.bankingsystem.customer.entity.ChequeBookStatus;
import com.bankingsystem.customer.exception.ForbiddenRequestException;
import com.bankingsystem.customer.exception.RequestAccountTypeException;
import com.bankingsystem.customer.exception.RequestLimitReachedException;
import com.bankingsystem.customer.exception.RequestStateException;
import com.bankingsystem.customer.helper.DecisionReason;
import com.bankingsystem.customer.helper.ServiceRequestNotifications;
import com.bankingsystem.customer.repository.ChequeBookRequestRepository;
import com.bankingsystem.customer.service.ChequeBookService;
import com.bankingsystem.customer.service.CustomerNotifier;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

@ExtendWith(MockitoExtension.class)
class ChequeBookServiceTest {

    private static final Long CUSTOMER = 7L;
    private static final Long ACCOUNT = 41L;
    private static final String ACCOUNT_NUMBER = "202600000041";

    @Mock
    private ChequeBookRequestRepository repository;

    @Mock
    private AccountClient accountClient;

    @Mock
    private CustomerNotifier notifier;

    private ChequeBookService service;

    @BeforeEach
    void setUp() {
        service = new ChequeBookService(repository, accountClient, notifier);
        CallerContext.set(new AuthenticatedCaller("journey", 1L, CUSTOMER, "CUSTOMER"));
    }

    @AfterEach
    void tearDown() {
        CallerContext.clear();
    }

    private void asAdmin() {
        CallerContext.set(new AuthenticatedCaller("admin", 2L, null, "ADMIN"));
    }

    private AccountDto account(String type) {
        return AccountDto.builder()
                .id(ACCOUNT)
                .customerId(CUSTOMER)
                .accountNumber(ACCOUNT_NUMBER)
                .iban("EG380019000500000000263180002")
                .balance(new BigDecimal("1200.00"))
                .accountType(type)
                .active(true)
                .build();
    }

    private void theAccountIs(AccountDto account) {
        when(accountClient.getAccountById(ACCOUNT)).thenReturn(ApiResponse.ok(account));
    }

    private ChequeBookRequest request(ChequeBookStatus status, String language) {
        return ChequeBookRequest.builder()
                .id(11L)
                .reference("CB-2026-000011")
                .customerId(CUSTOMER)
                .accountId(ACCOUNT)
                .accountNumber(ACCOUNT_NUMBER)
                .leaves(50)
                .status(status)
                .submittedAt(Instant.now().minus(2, ChronoUnit.DAYS))
                .language(language)
                .build();
    }

    @Test
    void anAccountTheAccountServiceRefusesIsRefusedAsForbiddenHereToo() {
        when(accountClient.getAccountById(ACCOUNT)).thenThrow(feign(403));

        ForbiddenRequestException refused = assertThrows(ForbiddenRequestException.class,
                () -> service.submit(ask(), "en"));

        assertEquals("That account is not yours", refused.getMessage());
    }

    private feign.FeignException feign(int status) {
        feign.Request request = feign.Request.create(feign.Request.HttpMethod.GET,
                "/api/v1/accounts/" + ACCOUNT, java.util.Map.of(), null,
                java.nio.charset.StandardCharsets.UTF_8, null);
        feign.Response response = feign.Response.builder()
                .status(status)
                .reason("refused")
                .request(request)
                .headers(java.util.Map.of())
                .build();
        return feign.FeignException.errorStatus("AccountClient#getAccountById", response);
    }

    private CreateChequeBookRequest ask() {
        return CreateChequeBookRequest.builder().accountId(ACCOUNT).leaves(50).build();
    }

    @Test
    void aChequeBookOnASavingsAccountIsRefused() {
        theAccountIs(account("SAVINGS"));

        assertThrows(RequestAccountTypeException.class, () -> service.submit(ask(), "en"));
        verify(repository, never()).save(any());
    }

    @Test
    void aChequeBookOnAFixedDepositIsRefused() {
        theAccountIs(account("FIXED_DEPOSIT"));

        assertThrows(RequestAccountTypeException.class, () -> service.submit(ask(), "en"));
    }

    @Test
    void aCurrentAccountTakesTheRequestInTheLanguageItWasFiledIn() {
        theAccountIs(account("CURRENT"));
        when(repository.countByAccountIdAndStatusIn(eq(ACCOUNT), anyCollection())).thenReturn(0L);
        when(repository.countByCustomerIdAndStatusIn(eq(CUSTOMER), anyCollection())).thenReturn(0L);
        when(repository.save(any())).thenAnswer(invocation -> {
            ChequeBookRequest saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(11L);
            }
            return saved;
        });

        ChequeBookRequestDto dto = service.submit(ask(), "ar-EG,ar;q=0.9,en;q=0.8");

        assertEquals(ChequeBookStatus.SUBMITTED, dto.getStatus());
        assertEquals("CB-" + LocalDate.now().getYear() + "-000011", dto.getReference());
        ArgumentCaptor<ChequeBookRequest> saved = ArgumentCaptor.forClass(ChequeBookRequest.class);
        verify(repository, atLeastOnce()).save(saved.capture());
        assertEquals("ar", saved.getValue().getLanguage());
    }

    @Test
    void anAccountThatAlreadyHasARequestInProgressTakesNoSecondOne() {
        theAccountIs(account("CURRENT"));
        when(repository.countByAccountIdAndStatusIn(eq(ACCOUNT), anyCollection())).thenReturn(1L);

        assertThrows(RequestLimitReachedException.class, () -> service.submit(ask(), "en"));
        verify(repository, never()).save(any());
    }

    @Test
    void aCustomerWithThreeOpenRequestsIsRefusedAFourth() {
        theAccountIs(account("CURRENT"));
        when(repository.countByAccountIdAndStatusIn(eq(ACCOUNT), anyCollection())).thenReturn(0L);
        when(repository.countByCustomerIdAndStatusIn(eq(CUSTOMER), anyCollection())).thenReturn(3L);

        assertThrows(RequestLimitReachedException.class, () -> service.submit(ask(), "en"));
        verify(repository, never()).save(any());
    }

    @Test
    void anotherCustomersAccountIsOutOfReach() {
        AccountDto someoneElses = account("CURRENT");
        someoneElses.setCustomerId(99L);
        theAccountIs(someoneElses);

        assertThrows(ForbiddenRequestException.class, () -> service.submit(ask(), "en"));
    }

    @Test
    void aCustomerCanStillCancelAfterTheBankApproved() {
        ChequeBookRequest approved = request(ChequeBookStatus.APPROVED, "en");
        when(repository.findById(11L)).thenReturn(Optional.of(approved));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ChequeBookRequestDto dto = service.cancel(11L);

        assertEquals(ChequeBookStatus.CANCELLED, dto.getStatus());
        assertEquals(DecisionReason.CANCELLED_BY_CUSTOMER, dto.getDecisionReason());
    }

    @Test
    void aSubmittedRequestCanStillBeCancelled() {
        when(repository.findById(11L)).thenReturn(Optional.of(request(ChequeBookStatus.SUBMITTED, "en")));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals(ChequeBookStatus.CANCELLED, service.cancel(11L).getStatus());
    }

    @Test
    void anIssuedRequestCannotBeCancelled() {
        when(repository.findById(11L)).thenReturn(Optional.of(request(ChequeBookStatus.ISSUED, "en")));

        assertThrows(RequestStateException.class, () -> service.cancel(11L));
    }

    @Test
    void issuingKeepsTheTimeTheBankApproved() {
        ChequeBookRequest approved = request(ChequeBookStatus.APPROVED, "en");
        Instant approvedAt = Instant.now().minus(3, ChronoUnit.HOURS);
        approved.setDecidedAt(approvedAt);
        when(repository.findById(11L)).thenReturn(Optional.of(approved));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        asAdmin();

        ChequeBookRequestDto dto = service.issue(11L);

        assertEquals(ChequeBookStatus.ISSUED, dto.getStatus());
        assertEquals(approvedAt, dto.getDecidedAt());
    }

    @Test
    void approvalReachesTheCustomerInTheLanguageTheyFiledIn() {
        ChequeBookRequest submitted = request(ChequeBookStatus.SUBMITTED, "ar");
        when(repository.findById(11L)).thenReturn(Optional.of(submitted));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        asAdmin();

        service.approve(11L);

        ArgumentCaptor<ServiceRequestNotifications.Text> text =
                ArgumentCaptor.forClass(ServiceRequestNotifications.Text.class);
        verify(notifier).notifyCustomer(eq(CUSTOMER), eq("CHEQUE_BOOK"), text.capture());
        assertTrue(text.getValue().title().contains("تمت الموافقة"), text.getValue().title());
        assertTrue(text.getValue().message().contains("CB-2026-000011"), text.getValue().message());
        assertTrue(text.getValue().message().contains(ACCOUNT_NUMBER), text.getValue().message());
    }

    @Test
    void rejectionCarriesTheBanksReason() {
        ChequeBookRequest submitted = request(ChequeBookStatus.SUBMITTED, "en");
        when(repository.findById(11L)).thenReturn(Optional.of(submitted));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        asAdmin();

        service.reject(11L, "The account has a stop on it");

        ArgumentCaptor<ServiceRequestNotifications.Text> text =
                ArgumentCaptor.forClass(ServiceRequestNotifications.Text.class);
        verify(notifier).notifyCustomer(eq(CUSTOMER), eq("CHEQUE_BOOK"), text.capture());
        assertTrue(text.getValue().message().contains("The account has a stop on it"), text.getValue().message());
        assertTrue(text.getValue().message().contains("CB-2026-000011"), text.getValue().message());
    }

    @Test
    void aRejectionWithNoReasonStillSaysSomething() {
        ChequeBookRequest submitted = request(ChequeBookStatus.SUBMITTED, "en");
        when(repository.findById(11L)).thenReturn(Optional.of(submitted));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        asAdmin();

        ChequeBookRequestDto dto = service.reject(11L, "  ");

        assertEquals(DecisionReason.REJECTED_BY_BANK, dto.getDecisionReason());
        ArgumentCaptor<ServiceRequestNotifications.Text> text =
                ArgumentCaptor.forClass(ServiceRequestNotifications.Text.class);
        verify(notifier).notifyCustomer(eq(CUSTOMER), eq("CHEQUE_BOOK"), text.capture());
        assertTrue(text.getValue().message().contains("rejected by the bank"), text.getValue().message());
    }

    @Test
    void aRequestThatWasNeverApprovedCannotBeIssued() {
        when(repository.findById(11L)).thenReturn(Optional.of(request(ChequeBookStatus.SUBMITTED, "en")));
        asAdmin();

        assertThrows(RequestStateException.class, () -> service.issue(11L));
    }

    @Test
    void aCustomerCannotApproveTheirOwnRequest() {
        assertThrows(ForbiddenRequestException.class, () -> service.approve(11L));
        verify(repository, never()).findById(anyLong());
    }

    @Test
    void cancellingLeavesTheRequestWithoutADecisionTimeOfItsOwn() {
        ChequeBookRequest submitted = request(ChequeBookStatus.SUBMITTED, "en");
        assertNull(submitted.getDecidedAt());
        when(repository.findById(11L)).thenReturn(Optional.of(submitted));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.cancel(11L);

        assertEquals(ChequeBookStatus.CANCELLED, submitted.getStatus());
    }
}
