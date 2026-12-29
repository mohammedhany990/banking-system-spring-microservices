package com.bankingsystem.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SessionWorldFilterTest {

    private final SessionWorldFilter filter = new SessionWorldFilter();

    @AfterEach
    void clear() {
        CallerContext.clear();
    }

    @Test
    void aCustomerTokenIsRefusedOnAnOperatorEndpointWithAReadableBody() throws Exception {
        CallerContext.set(new AuthenticatedCaller("sara", 2L, 9L, WorldPolicyHolder.CUSTOMER));
        MockHttpServletRequest request = new MockHttpServletRequest("GET",
                "/account-service/api/v1/admin/accounts/requests");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(chain.getRequest()).isNull();
        assertThat(response.getContentAsString())
                .contains("CUSTOMER_SESSION_ON_OPERATOR_API")
                .contains("operations console");
    }

    @Test
    void anOperatorTokenIsRefusedOnACustomerEndpoint() throws Exception {
        CallerContext.set(new AuthenticatedCaller("admin@admin.com", 1L, null, WorldPolicyHolder.OPERATOR));
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest("POST", "/transaction-service/api/v1/transactions/transfer"),
                response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(chain.getRequest()).isNull();
        assertThat(response.getContentAsString())
                .contains("OPERATOR_SESSION_ON_CUSTOMER_API")
                .contains("customer API");
    }

    @Test
    void eachWorldPassesItsOwnApi() throws Exception {
        CallerContext.set(new AuthenticatedCaller("admin@admin.com", 1L, null, WorldPolicyHolder.OPERATOR));
        MockHttpServletResponse operatorResponse = new MockHttpServletResponse();
        MockFilterChain operatorChain = new MockFilterChain();
        filter.doFilter(new MockHttpServletRequest("GET", "/admin-service/api/v1/admin/summary"),
                operatorResponse, operatorChain);
        assertThat(operatorChain.getRequest()).isNotNull();

        CallerContext.set(new AuthenticatedCaller("sara", 2L, 9L, WorldPolicyHolder.CUSTOMER));
        MockFilterChain customerChain = new MockFilterChain();
        filter.doFilter(new MockHttpServletRequest("GET", "/account-service/api/v1/accounts/7"),
                new MockHttpServletResponse(), customerChain);
        assertThat(customerChain.getRequest()).isNotNull();
    }

    @Test
    void aRequestWithNoCallerIsLeftToTheEndpointToJudge() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(new MockHttpServletRequest("GET", "/account-service/api/v1/admin/accounts/requests"),
                new MockHttpServletResponse(), chain);
        assertThat(chain.getRequest()).isNotNull();
    }

    private static final class WorldPolicyHolder {
        private static final String OPERATOR = com.bankingsystem.contract.WorldPolicy.OPERATOR_ROLE;
        private static final String CUSTOMER = com.bankingsystem.contract.WorldPolicy.CUSTOMER_ROLE;
    }
}
