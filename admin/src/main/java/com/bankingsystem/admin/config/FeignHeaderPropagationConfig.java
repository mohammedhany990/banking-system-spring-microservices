package com.bankingsystem.admin.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.bankingsystem.contract.WorldPolicy;
import com.bankingsystem.security.InternalCall;
import com.bankingsystem.security.InternalCallToken;

import feign.RequestInterceptor;

/**
 * What leaves this service carrying the operator's own token, and what leaves it as the bank.
 *
 * The operator's token goes only to the operations API, where an operations session belongs and
 * where the receiving service checks the role itself. A call that lands anywhere else - the
 * teller's money movement is one - leaves as the bank instead, with no person's token on it, so a
 * staff action never arrives at a customer endpoint looking like a customer's request. The
 * operator's authority was already checked here, at the console's gate, and is written to the
 * audit trail here.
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
            boolean operatorPath = WorldPolicy.isOperatorPath(template.path());
            var attributes = RequestContextHolder.getRequestAttributes();
            if (operatorPath && attributes instanceof ServletRequestAttributes servlet) {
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
