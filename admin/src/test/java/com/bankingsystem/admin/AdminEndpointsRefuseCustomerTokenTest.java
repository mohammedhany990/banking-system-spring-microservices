package com.bankingsystem.admin;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Every admin endpoint, one test each, refusing a customer's token.
 *
 * One test for the group would prove the group; these prove each endpoint. The token is a real one
 * signed with the service's own secret and carrying the CUSTOMER role, so what fails here is the
 * role check inside the service, not a missing token.
 */
@SpringBootTest(properties = {
        "jwt.secret=test-secret-test-secret-test-secret-123456",
        "INTERNAL_SERVICE_TOKEN=test-internal-service-token-0123456789",
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false"
})
@AutoConfigureMockMvc
class AdminEndpointsRefuseCustomerTokenTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-123456";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void summaryRefusesCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/summary"));
    }

    @Test
    void customerSearchRefusesCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/customers").param("search", "x"));
    }

    @Test
    void customerFileRefusesCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/customers/1/file"));
    }

    @Test
    void customerStatusRefusesCustomerToken() throws Exception {
        expectRefused(json(post("/api/v1/admin/customers/1/status"),
                "{\"status\":\"FROZEN\",\"reason\":\"because\"}"));
    }

    @Test
    void accountApplicationsRefuseCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/account-applications"));
    }

    @Test
    void accountApplicationReviewRefusesCustomerToken() throws Exception {
        expectRefused(post("/api/v1/admin/account-applications/1/review"));
    }

    @Test
    void accountApplicationDecisionRefusesCustomerToken() throws Exception {
        expectRefused(json(post("/api/v1/admin/account-applications/1/decision"),
                "{\"approved\":true,\"reason\":\"because\"}"));
    }

    @Test
    void loanApplicationsRefuseCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/loans").param("status", "PENDING"));
    }

    @Test
    void loanDecisionRefusesCustomerToken() throws Exception {
        expectRefused(json(post("/api/v1/admin/loans/1/decision"),
                "{\"approved\":true,\"reason\":\"because\"}"));
    }

    @Test
    void tellerWithdrawalsRefuseCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/teller/withdrawals").param("accountId", "1"));
    }

    @Test
    void tellerWithdrawalRefusesCustomerToken() throws Exception {
        expectRefused(json(post("/api/v1/admin/teller/withdrawals"),
                "{\"accountId\":1,\"amount\":1,\"reference\":\"BR-1\"}"));
    }

    @Test
    void auditLogRefusesCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/audit"));
    }

    @Test
    void userSearchRefusesCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/users").param("search", "x"));
    }

    @Test
    void roleChangeRefusesCustomerToken() throws Exception {
        expectRefused(json(patch("/api/v1/admin/users/1/role"), "{\"role\":\"ADMIN\",\"reason\":\"because\"}"));
    }

    @Test
    void userStatusChangeRefusesCustomerToken() throws Exception {
        expectRefused(json(patch("/api/v1/admin/users/1/status"),
                "{\"active\":false,\"reason\":\"because\"}"));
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
