package com.bankingsystem.customer.admin;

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

import com.bankingsystem.customer.config.CustomerFailureAdvice;
import com.bankingsystem.security.IdentityFilter;
import com.bankingsystem.security.TokenVerifier;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** Every admin endpoint in the customer service, one test each, refusing a customer's token. */
class AdminCustomerEndpointsRefuseCustomerTokenTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-123456";

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new AdminCustomerController(mock(AdminCustomerService.class)))
                .setControllerAdvice(new CustomerFailureAdvice(new SimpleMeterRegistry()))
                .addFilters(new IdentityFilter(new TokenVerifier(SECRET, false)))
                .build();
    }

    @Test
    void searchRefusesCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/customers"));
    }

    @Test
    void findRefusesCustomerToken() throws Exception {
        expectRefused(get("/api/v1/admin/customers/1"));
    }

    @Test
    void statusRefusesCustomerToken() throws Exception {
        expectRefused(json(post("/api/v1/admin/customers/1/status"),
                "{\"status\":\"FROZEN\",\"reason\":\"because\"}"));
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
