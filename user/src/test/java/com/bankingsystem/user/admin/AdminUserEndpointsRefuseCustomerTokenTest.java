package com.bankingsystem.user.admin;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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

import com.bankingsystem.security.IdentityFilter;
import com.bankingsystem.security.SessionWorldFilter;
import com.bankingsystem.security.TokenVerifier;
import com.bankingsystem.user.config.UserFailureAdvice;
import com.bankingsystem.user.service.AuditService;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** Every admin endpoint in the user service, one test each, refusing a customer's token. */
class AdminUserEndpointsRefuseCustomerTokenTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-123456";

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        AdminUserService adminUserService = mock(AdminUserService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new AdminUserController(adminUserService),
                        new AdminAuditController(mock(AuditService.class), adminUserService))
                .setControllerAdvice(new UserFailureAdvice(new SimpleMeterRegistry()))
                .addFilters(new IdentityFilter(new TokenVerifier(SECRET)), new SessionWorldFilter())
                .build();
    }

    @Test
    void userSearchRefusesCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/users"));
    }

    @Test
    void roleChangeRefusesCustomerToken() throws Exception {
        expectRefused(json(patch("/api/v1/admin/users/1/role"), "{\"role\":\"ADMIN\",\"reason\":\"because\"}"));
    }

    @Test
    void statusChangeRefusesCustomerToken() throws Exception {
        expectRefused(json(patch("/api/v1/admin/users/1/status"), "{\"active\":false,\"reason\":\"because\"}"));
    }

    @Test
    void statusByCustomerRefusesCustomerToken() throws Exception {
        expectRefused(json(patch("/api/v1/admin/users/by-customer/1/status"),
                "{\"active\":false,\"reason\":\"because\"}"));
    }

    @Test
    void auditEntriesRefuseCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/audit/entries"));
    }

    @Test
    void auditEventTypesRefuseCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/audit/event-types"));
    }

    @Test
    void auditWriteRefusesCustomerToken() throws Exception {
        expectRefused(json(post("/api/v1/admin/audit/entries"),
                "{\"eventType\":\"ROLE_CHANGED\",\"details\":\"x\"}"));
    }

    private void expectRefused(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request.header("Authorization", "Bearer " + customerToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CUSTOMER_SESSION_ON_OPERATOR_API"));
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
