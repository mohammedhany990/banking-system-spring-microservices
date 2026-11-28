package com.bankingsystem.transaction.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import feign.RequestInterceptor;

@Configuration
public class FeignHeaderPropagationConfig {

    private static final List<String> FORWARDED = List.of(
            "X-User-Name", "X-User-Id", "X-Customer-Id", "X-User-Role");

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
