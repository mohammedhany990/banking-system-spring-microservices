package com.bankingsystem.customer.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.bankingsystem.contract.WorldPolicy;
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
 */
@Configuration
public class FeignHeaderPropagationConfig {

    private static final List<String> FORWARDED = List.of("Authorization");

    private final String internalToken;

    public FeignHeaderPropagationConfig(InternalCallToken internalCallToken) {
        this.internalToken = internalCallToken.value();
    }

    @Bean
    public RequestInterceptor forwardedIdentityHeaders() {
        return template -> {
            boolean bankOnly = "notification-service".equals(template.feignTarget().name())
                    || InternalCall.ROLE.equals(actingAs());
            boolean internal = WorldPolicy.isInternalPath(template.path());
            if (!internal && !bankOnly) {
                var attributes = RequestContextHolder.getRequestAttributes();
                if (attributes instanceof ServletRequestAttributes servlet) {
                    for (String header : FORWARDED) {
                        String value = servlet.getRequest().getHeader(header);
                        if (value != null) {
                            template.header(header, value);
                        }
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
