package com.bankingsystem.user.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import feign.RequestInterceptor;

/**
 * Carries who is calling into the next service: the person's token when there is one, and the
 * bank's own identity when the call has no person behind it, such as a scheduled run or a
 * registration. The receiving service takes the person first and falls back to the bank's
 * identity only when the token is absent.
 */
@Configuration
public class FeignHeaderPropagationConfig {

    /**
     * The header the other services read as the bank's own call. The user service does not depend
     * on the security module, so the name is repeated here rather than pulling that module's
     * filters into this service.
     */
    private static final String INTERNAL_CALL_HEADER = "X-Internal-Service-Token";

    private static final List<String> FORWARDED = List.of("Authorization");

    private final String internalToken;

    public FeignHeaderPropagationConfig(@Value("${banking.internal-token:${INTERNAL_SERVICE_TOKEN:}}") String internalToken) {
        if (internalToken == null || internalToken.isBlank()) {
            throw new IllegalStateException("INTERNAL_SERVICE_TOKEN is not set. Registration and sign-in call the "
                    + "customer service as the bank itself, so this service will not start without it. Set it in "
                    + "the environment, or in .env for docker compose.");
        }
        this.internalToken = internalToken;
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
            template.header(INTERNAL_CALL_HEADER, internalToken);
        };
    }
}
