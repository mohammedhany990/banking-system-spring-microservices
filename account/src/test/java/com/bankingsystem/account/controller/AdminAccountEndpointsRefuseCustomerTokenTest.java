package com.bankingsystem.account.controller;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.bankingsystem.account.config.AccountFailureAdvice;
import com.bankingsystem.account.service.AccountApplicationService;
import com.bankingsystem.account.service.AccountAuditTrail;
import com.bankingsystem.account.service.AdminAccountService;
import com.bankingsystem.security.IdentityFilter;
import com.bankingsystem.security.TokenVerifier;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * Every admin endpoint in the account service, one test each, refusing a customer's token.
 *
 * The filter that verifies the token is the real one, so what refuses the call is the role check
 * inside the service, not a missing header. These endpoints are also called by the admin service,
 * which is exactly why a bypass here would matter.
 */
class AdminAccountEndpointsRefuseCustomerTokenTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-123456";

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new AdminAccountController(mock(AdminAccountService.class),
                        mock(AccountApplicationService.class), mock(AccountAuditTrail.class)))
                .setControllerAdvice(new AccountFailureAdvice(new SimpleMeterRegistry()))
                .addFilters(new IdentityFilter(new TokenVerifier(SECRET)))
                .build();
    }

    @Test
    void applicationsRefuseCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/accounts/applications"));
    }

    @Test
    void startReviewRefusesCustomerToken() throws Exception {
        expectRefused(post("/api/v1/admin/accounts/applications/1/review"));
    }

    @Test
    void decisionRefusesCustomerToken() throws Exception {
        expectRefused(json(post("/api/v1/admin/accounts/applications/1/decision"),
                "{\"approved\":true,\"reason\":\"because\"}"));
    }

    @Test
    void customerAccountsRefuseCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/accounts/customer/1"));
    }

    @Test
    void freezeRefusesCustomerToken() throws Exception {
        expectRefused(json(post("/api/v1/admin/accounts/customer/1/freeze"), "{\"reason\":\"because\"}"));
    }

    @Test
    void reactivateRefusesCustomerToken() throws Exception {
        expectRefused(json(post("/api/v1/admin/accounts/customer/1/reactivate"), "{\"reason\":\"because\"}"));
    }

    @Test
    void summaryRefusesCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/accounts/summary"));
    }

    @Test
    void auditRefusesCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/accounts/audit"));
    }

    private void expectRefused(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request.header("Authorization", "Bearer " + customerToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private String customerToken() {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        return Jwts.builder()
                .subject("customer")
                .claim("uid", 2L)
                .claim("cid", 2L)
                .claim("role", "CUSTOMER")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(600)))
                .signWith(key)
                .compact();
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
