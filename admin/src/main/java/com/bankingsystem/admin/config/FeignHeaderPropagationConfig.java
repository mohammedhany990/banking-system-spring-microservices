package com.bankingsystem.admin.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.bankingsystem.security.InternalCall;
import com.bankingsystem.security.InternalCallToken;

import feign.RequestInterceptor;

/**
 * The console's own calls leave this service as the bank, never as the operator who pressed the
 * button. The operator's authority is checked here, at the console's gate, and written to the
 * audit trail here; the services behind only ever see the bank's credential, so no staff action
 * travels on a person's token and none of them can land on a customer endpoint as a customer.
 */
@Configuration
public class FeignHeaderPropagationConfig {

    private final String internalToken;

    public FeignHeaderPropagationConfig(InternalCallToken internalCallToken) {
        this.internalToken = internalCallToken.value();
    }

    @Bean
    public RequestInterceptor forwardedIdentityHeaders() {
        return template -> {
            if (!internalToken.isBlank()) {
                template.header(InternalCall.HEADER, internalToken);
            }
        };
    }
}
