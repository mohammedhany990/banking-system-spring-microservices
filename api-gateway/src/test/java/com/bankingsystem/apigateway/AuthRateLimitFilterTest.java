package com.bankingsystem.apigateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

class AuthRateLimitFilterTest {

    private static final String LOGIN = "/user-service/api/v1/auth/login";
    private static final String PROFILE = "/user-service/api/v1/auth/me";
    private static final String ACCOUNTS = "/account-service/api/v1/accounts";

    private final AuthRateLimitFilter filter = new AuthRateLimitFilter(100, Duration.ofMinutes(1));

    @Test
    void aBurstOfSignInCallsIsTurnedAwayOnceTheCeilingIsReached() {
        for (int call = 0; call < 100; call++) {
            assertThat(call(LOGIN, "203.0.113.9").status).isNull();
        }

        Answer refused = call(LOGIN, "203.0.113.9");

        assertThat(refused.status).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(refused.reached).isFalse();
        assertThat(refused.body).contains("TOO_MANY_REQUESTS");
    }

    @Test
    void anotherAddressKeepsItsOwnAllowance() {
        for (int call = 0; call < 100; call++) {
            call(LOGIN, "203.0.113.9");
        }

        assertThat(call(LOGIN, "198.51.100.4").status).isNull();
    }

    @Test
    void readingTheProfileIsNeverCountedBecauseEveryPageLoadDoesIt() {
        for (int call = 0; call < 500; call++) {
            assertThat(call(PROFILE, "203.0.113.9").status).isNull();
        }

        // and the allowance for guesses is untouched by all of those reads
        for (int call = 0; call < 100; call++) {
            assertThat(call(LOGIN, "203.0.113.9").status).isNull();
        }
        assertThat(call(LOGIN, "203.0.113.9").status).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void ordinaryRoutesAreNotCounted() {
        for (int call = 0; call < 150; call++) {
            assertThat(call(ACCOUNTS, "203.0.113.9").status).isNull();
        }
    }

    @Test
    void aCallWithNoAddressIsLeftAlone() {
        for (int call = 0; call < 150; call++) {
            assertThat(callWithoutAddress(LOGIN).status).isNull();
        }
    }

    private Answer call(String path, String address) {
        MockServerHttpRequest request = MockServerHttpRequest.post(path)
                .header(ClientAddressFilter.CLIENT_IP, address)
                .build();
        return run(MockServerWebExchange.from(request));
    }

    private Answer callWithoutAddress(String path) {
        return run(MockServerWebExchange.from(MockServerHttpRequest.post(path).build()));
    }

    private Answer run(MockServerWebExchange exchange) {
        AtomicBoolean reached = new AtomicBoolean(false);
        AtomicInteger calls = new AtomicInteger();
        GatewayFilterChain chain = new GatewayFilterChain() {
            @Override
            public Mono<Void> filter(ServerWebExchange filtered) {
                reached.set(true);
                calls.incrementAndGet();
                return Mono.empty();
            }
        };
        filter.filter(exchange, chain).block();
        var status = exchange.getResponse().getStatusCode();
        String body = status == null ? "" : exchange.getResponse().getBodyAsString().block();
        return new Answer(status, reached.get(), body == null ? "" : body);
    }

    private record Answer(org.springframework.http.HttpStatusCode status, boolean reached, String body) {
    }
}
