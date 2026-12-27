package com.bankingsystem.apigateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

class ClientAddressFilterTest {

    private static final String LOGIN = "/user-service/api/v1/auth/login";

    private final ClientAddressFilter filter = new ClientAddressFilter();

    @Test
    void aCallerFromOutsideIsTakenAtTheAddressOfItsOwnConnection() {
        MockServerHttpRequest request = MockServerHttpRequest.get(LOGIN)
                .remoteAddress(new InetSocketAddress("198.51.100.7", 51000))
                .header("X-Real-IP", "203.0.113.9")
                .header("X-Forwarded-For", "203.0.113.9")
                .header("X-Client-Ip", "203.0.113.9")
                .build();

        assertThat(forwarded(exchange(request)).getFirst("X-Client-Ip")).isEqualTo("198.51.100.7");
    }

    @Test
    void aCallBehindTheProxyIsTakenAtTheAddressTheProxyRecorded() {
        MockServerHttpRequest request = MockServerHttpRequest.get(LOGIN)
                .remoteAddress(new InetSocketAddress("172.18.0.5", 51000))
                .header("X-Real-IP", "203.0.113.9")
                .header("X-Forwarded-For", "10.0.0.4, 203.0.113.9")
                .header("X-Client-Ip", "1.2.3.4")
                .build();

        assertThat(forwarded(exchange(request)).getFirst("X-Client-Ip")).isEqualTo("203.0.113.9");
    }

    @Test
    void theForwardedChainIsTheFallbackWhenTheProxyRecordedNothingElse() {
        MockServerHttpRequest request = MockServerHttpRequest.get(LOGIN)
                .remoteAddress(new InetSocketAddress("172.18.0.5", 51000))
                .header("X-Forwarded-For", "10.0.0.4, 203.0.113.9")
                .build();

        assertThat(forwarded(exchange(request)).getFirst("X-Client-Ip")).isEqualTo("203.0.113.9");
    }

    @Test
    void aCallFromInsideTheStackThatClaimsAnAddressFallsBackToItsOwn() {
        MockServerHttpRequest request = MockServerHttpRequest.get(LOGIN)
                .remoteAddress(new InetSocketAddress("127.0.0.1", 51000))
                .header("X-Client-Ip", "1.2.3.4")
                .build();

        assertThat(forwarded(exchange(request)).getFirst("X-Client-Ip")).isEqualTo("127.0.0.1");
    }

    @Test
    void everyAddressTheStackItselfUsesCountsAsInside() {
        assertThat(ClientAddressFilter.isInsideTheStack("10.1.2.3")).isTrue();
        assertThat(ClientAddressFilter.isInsideTheStack("172.18.0.5")).isTrue();
        assertThat(ClientAddressFilter.isInsideTheStack("172.31.255.254")).isTrue();
        assertThat(ClientAddressFilter.isInsideTheStack("192.168.1.20")).isTrue();
        assertThat(ClientAddressFilter.isInsideTheStack("127.0.0.1")).isTrue();
        assertThat(ClientAddressFilter.isInsideTheStack("172.32.0.1")).isFalse();
        assertThat(ClientAddressFilter.isInsideTheStack("203.0.113.9")).isFalse();
    }

    private MockServerWebExchange exchange(MockServerHttpRequest request) {
        return MockServerWebExchange.from(request);
    }

    private HttpHeaders forwarded(MockServerWebExchange exchange) {
        HttpHeaders[] seen = new HttpHeaders[1];
        GatewayFilterChain chain = filtered -> {
            seen[0] = filtered.getRequest().getHeaders();
            return Mono.empty();
        };
        filter.filter(exchange, chain).block();
        return seen[0];
    }
}
