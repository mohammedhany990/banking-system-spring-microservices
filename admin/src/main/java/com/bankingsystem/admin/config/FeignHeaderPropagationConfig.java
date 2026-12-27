package com.bankingsystem.admin.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import feign.RequestInterceptor;

/**
 * The administrator's own token goes with every call this service makes. Each service it calls
 * verifies that token and checks the role itself, so nothing here is trusted by being forwarded.
 */
@Configuration
public class FeignHeaderPropagationConfig {

    private static final List<String> FORWARDED = List.of("Authorization");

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
        };
    }
}
