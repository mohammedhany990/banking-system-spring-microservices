package com.bankingsystem.account.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.security.InternalCall;
import com.bankingsystem.security.InternalCallToken;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import feign.Target;

class FeignHeaderPropagationConfigTest {

    private static final String OPERATOR_TOKEN = "operator-token";
    private static final String BANK_TOKEN = "0123456789abcdef0123456789abcdef0123456789abcdef";

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void anOperatorsCustomerLookupLeavesAsTheBank() {
        actingAsOperator();
        RequestTemplate template = callTo("customer-service");

        interceptor().apply(template);

        assertThat(header(template, "Authorization")).isNull();
        assertThat(header(template, InternalCall.HEADER)).isEqualTo(BANK_TOKEN);
    }

    @Test
    void anOperatorsOperationsCallKeepsTheirToken() {
        actingAsOperator();
        RequestTemplate template = callTo("account-service");

        interceptor().apply(template);

        assertThat(header(template, "Authorization")).isEqualTo("Bearer " + OPERATOR_TOKEN);
        assertThat(header(template, InternalCall.HEADER)).isEqualTo(BANK_TOKEN);
    }

    private static void actingAsOperator() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + OPERATOR_TOKEN);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        CallerContext.set(new AuthenticatedCaller("operator@bank.test", 1L, null, "ADMIN"));
    }

    private RequestInterceptor interceptor() {
        return new FeignHeaderPropagationConfig(new InternalCallToken(BANK_TOKEN)).forwardedIdentityHeaders();
    }

    private static RequestTemplate callTo(String service) {
        RequestTemplate template = new RequestTemplate();
        template.feignTarget(new Target.HardCodedTarget<>(Object.class, service, "http://" + service));
        return template;
    }

    private static String header(RequestTemplate template, String name) {
        List<String> values = new ArrayList<>();
        template.headers().forEach((key, found) -> {
            if (key.equalsIgnoreCase(name)) {
                values.addAll(found);
            }
        });
        return values.isEmpty() ? null : values.get(0);
    }
}
