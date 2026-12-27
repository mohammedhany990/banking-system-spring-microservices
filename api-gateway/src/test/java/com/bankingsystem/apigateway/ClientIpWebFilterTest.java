package com.bankingsystem.apigateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;

class ClientIpWebFilterTest {

    private static final String TRUSTED = "127.0.0.1/32,10.0.0.0/8,172.16.0.0/12";

    private final ClientIpWebFilter filter = new ClientIpWebFilter(TRUSTED);

    @Test
    void aDirectCallerCannotChooseItsRecordedAddress() {
        HttpHeaders forwarded = forwardedHeaders(MockServerHttpRequest.get("/user-service/api/v1/auth/login")
                .remoteAddress(new InetSocketAddress("203.0.113.9", 51000))
                .header("X-Forwarded-For", "10.9.9.9")
                .header("X-Real-IP", "10.9.9.9")
                .header("X-Client-IP", "10.9.9.9")
                .header("Forwarded", "for=10.9.9.9"));

        assertThat(forwarded.getFirst("X-Client-IP")).isEqualTo("203.0.113.9");
        assertThat(forwarded.containsKey("X-Forwarded-For")).isFalse();
        assertThat(forwarded.containsKey("X-Real-IP")).isFalse();
        assertThat(forwarded.containsKey("Forwarded")).isFalse();
    }

    @Test
    void aTrustedProxyReportsTheAddressItSaw() {
        HttpHeaders forwarded = forwardedHeaders(MockServerHttpRequest.get("/user-service/api/v1/auth/login")
                .remoteAddress(new InetSocketAddress("172.18.0.5", 41000))
                .header("X-Real-IP", "198.51.100.7"));

        assertThat(forwarded.getFirst("X-Client-IP")).isEqualTo("198.51.100.7");
    }

    @Test
    void aTrustedProxyThatReportsNonsenseFallsBackToItsOwnAddress() {
        HttpHeaders forwarded = forwardedHeaders(MockServerHttpRequest.get("/user-service/api/v1/auth/login")
                .remoteAddress(new InetSocketAddress("172.18.0.5", 41000))
                .header("X-Real-IP", "not-an-address"));

        assertThat(forwarded.getFirst("X-Client-IP")).isEqualTo("172.18.0.5");
    }

    @Test
    void aForwardedListFromTheProxyUsesTheFirstEntry() {
        HttpHeaders forwarded = forwardedHeaders(MockServerHttpRequest.get("/user-service/api/v1/auth/login")
                .remoteAddress(new InetSocketAddress("172.18.0.5", 41000))
                .header("X-Real-IP", "198.51.100.7, 10.1.1.1"));

        assertThat(forwarded.getFirst("X-Client-IP")).isEqualTo("198.51.100.7");
    }

    @Test
    void aRequestWithNoConnectionAddressCarriesNoAddress() {
        HttpHeaders forwarded = forwardedHeaders(MockServerHttpRequest.get("/user-service/api/v1/auth/login")
                .header("X-Client-IP", "10.9.9.9"));

        assertThat(forwarded.containsKey("X-Client-IP")).isFalse();
    }

    @Test
    void anAddressOutsideTheTrustedRangesIsNeverBelieved() {
        HttpHeaders forwarded = forwardedHeaders(MockServerHttpRequest.get("/user-service/api/v1/auth/login")
                .remoteAddress(new InetSocketAddress("8.8.8.8", 41000))
                .header("X-Real-IP", "198.51.100.7"));

        assertThat(forwarded.getFirst("X-Client-IP")).isEqualTo("8.8.8.8");
    }

    private HttpHeaders forwardedHeaders(MockServerHttpRequest.BaseBuilder<?> builder) {
        MockServerWebExchange exchange = MockServerWebExchange.from(builder.build());
        HttpHeaders[] seen = new HttpHeaders[1];
        WebFilterChain chain = filtered -> {
            seen[0] = filtered.getRequest().getHeaders();
            return Mono.empty();
        };
        filter.filter(exchange, chain).block();
        return seen[0];
    }
}
