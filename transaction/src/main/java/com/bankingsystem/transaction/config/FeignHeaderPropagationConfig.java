package com.bankingsystem.transaction.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.bankingsystem.security.InternalCall;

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

    public FeignHeaderPropagationConfig(@Value("${banking.internal-token:${INTERNAL_SERVICE_TOKEN:}}") String internalToken) {
        this.internalToken = internalToken == null ? "" : internalToken;
    }

    @Bean
    public RequestInterceptor forwardedIdentityHeaders() {
        return template -> {
            var attributes = RequestContextHolder.getRequestAttributes();
            if (attributes instanceof ServletRequestAttributes servlet) {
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
}
