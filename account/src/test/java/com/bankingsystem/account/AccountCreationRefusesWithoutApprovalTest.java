package com.bankingsystem.account;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.Optional;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.bankingsystem.account.client.CustomerClient;
import com.bankingsystem.account.client.NotificationClient;
import com.bankingsystem.account.config.AccountFailureAdvice;
import com.bankingsystem.account.entity.AccountApplication;
import com.bankingsystem.account.entity.AccountApplicationStatus;
import com.bankingsystem.account.entity.AccountType;
import com.bankingsystem.account.helper.AccountMapper;
import com.bankingsystem.account.repository.AccountApplicationRepository;
import com.bankingsystem.account.repository.AccountRepository;
import com.bankingsystem.account.service.AccountApplicationService;
import com.bankingsystem.account.service.AccountAuditTrail;
import com.bankingsystem.account.service.AccountNumberAllocator;
import com.bankingsystem.account.service.AccountNumberGenerator;
import com.bankingsystem.account.service.AccountService;
import com.bankingsystem.account.service.AccountLookupRateLimiter;
import com.bankingsystem.security.IdentityFilter;
import com.bankingsystem.security.TokenVerifier;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class AccountCreationRefusesWithoutApprovalTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-123456";

    private final AccountApplicationRepository applications = mock(AccountApplicationRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final AccountNumberAllocator allocator = mock(AccountNumberAllocator.class);
    private final AccountNumberGenerator generator = mock(AccountNumberGenerator.class);

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        AccountApplicationService applicationService = new AccountApplicationService(applications, accounts,
                allocator, generator, new AccountMapper(),
                mock(AccountAuditTrail.class), mock(CustomerClient.class), mock(NotificationClient.class));
        AccountService accountService = new AccountService(accounts, mock(AccountLookupRateLimiter.class),
                new AccountMapper(), mock(CustomerClient.class), mock(NotificationClient.class));
        mockMvc = MockMvcBuilders
                .standaloneSetup(new com.bankingsystem.account.controller.AccountController(
                        mock(com.bankingsystem.security.InternalCallToken.class), accountService,
                        applicationService, mock(com.bankingsystem.account.helper.InternalCallAuthorizer.class)))
                .setControllerAdvice(new AccountFailureAdvice(new SimpleMeterRegistry()))
                .addFilters(new IdentityFilter(new TokenVerifier(SECRET)))
                .build();
    }

    @Test
    void aCustomerCannotCreateAnAccount() throws Exception {
        mockMvc.perform(opening(customerToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void anAdministratorCannotCreateAnAccountFromAnApplicationTheBankHasNotApproved() throws Exception {
        when(applications.findByIdForUpdate(5L)).thenReturn(Optional.of(waiting(AccountApplicationStatus.SUBMITTED)));

        mockMvc.perform(opening(adminToken()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("ACCOUNT_APPLICATION_NOT_APPROVED"));
    }

    @Test
    void anApprovedApplicationOpensItsAccountOnce() throws Exception {
        when(applications.findByIdForUpdate(5L)).thenReturn(Optional.of(waiting(AccountApplicationStatus.APPROVED)));
        when(applications.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(accounts.saveAndFlush(any())).thenAnswer(call -> {
            com.bankingsystem.account.entity.Account account = call.getArgument(0);
            account.setId(42L);
            return account;
        });
        when(allocator.allocate(any())).thenReturn("202612345678901");
        when(generator.ibanFor("202612345678901")).thenReturn("EG3800010001202612345678901");

        mockMvc.perform(opening(adminToken()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accountNumber").value("202612345678901"));
    }

    private MockHttpServletRequestBuilder opening(String token) {
        return post("/api/v1/accounts")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"applicationId\":5}");
    }

    private AccountApplication waiting(AccountApplicationStatus status) {
        return AccountApplication.builder()
                .id(5L)
                .customerId(7L)
                .fullName("Mona Adel")
                .nationalId("29001011234567")
                .dateOfBirth(LocalDate.of(1990, 1, 1))
                .address("12 Nile Street")
                .contactPhone("01000000000")
                .accountType(AccountType.SAVINGS)
                .status(status)
                .submittedAt(Instant.now())
                .build();
    }

    private String customerToken() {
        return token("customer", 2L, 2L, "CUSTOMER");
    }

    private String adminToken() {
        return token("operator.sara", 1L, null, "ADMIN");
    }

    private String token(String subject, Long userId, Long customerId, String role) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        io.jsonwebtoken.JwtBuilder builder = Jwts.builder()
                .subject(subject)
                .claim("uid", userId)
                .claim("role", role)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)));
        if (customerId != null) {
            builder.claim("cid", customerId);
        }
        return builder.signWith(key).compact();
    }
}
