package com.bankingsystem.account.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.bankingsystem.contract.IdentityForwarding;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.security.InternalCall;
import com.bankingsystem.security.InternalCallToken;

import feign.RequestInterceptor;

/**
 * Carries who is calling into the next service: the person's token when there is one, and the
 * bank's own identity when the call has no person behind it, such as a scheduled run or a
 * registration. The receiving service takes the person first and falls back to the bank's
 * identity only when the token is absent.
 *
 * The customer service is the exception: it is only ever called from here, never from a browser,
 * so a person's token on that call can only be a staff member's, which the customer API refuses.
 * Those calls leave as the bank, with the operator's authority already checked at the console.
 */
@Configuration
public class FeignHeaderPropagationConfig {

    private static final List<String> FORWARDED = List.of("Authorization");
    private static final String CUSTOMER_SERVICE = "customer-service";

    private final String internalToken;

    public FeignHeaderPropagationConfig(InternalCallToken internalCallToken) {
        this.internalToken = internalCallToken.value();
    }

    @Bean
    public RequestInterceptor forwardedIdentityHeaders() {
        return template -> {
            String target = template.feignTarget().name();
            boolean forwardPerson = IdentityForwarding.forwardsPersonToken(target, actingAs())
                    && !CUSTOMER_SERVICE.equals(target);
            var attributes = RequestContextHolder.getRequestAttributes();
            if (forwardPerson && attributes instanceof ServletRequestAttributes servlet) {
                for (String header : FORWARDED) {
                    String value = servlet.getRequest().getHeader(header);
                    if (value != null) {
                        template.header(header, value);
                    }
                }
            }
            if (!internalToken.isBlank()) {
                template.header(InternalCall.HEADER, internalToken);
            }
        };
    }

    private static String actingAs() {
        AuthenticatedCaller caller = CallerContext.current();
        return caller == null ? null : caller.role();
    }
}
