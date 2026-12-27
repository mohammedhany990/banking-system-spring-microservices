package com.bankingsystem.apigateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

class JwtAuthFilterTest {

    private static final String SECRET = "test-secret-key-0123456789abcdef0123456789";

    private final JwtAuthFilter filter = new JwtAuthFilter(SECRET, true);

    @Test
    void aPublicPathIsCarriedWithoutAToken() {
        assertThat(call("/user-service/api/v1/auth/login").status).isNull();
    }

    @Test
    void aSiblingOfAPublicPathStillNeedsAToken() {
        Answer answer = call("/user-service/api/v1/auth/login-history");

        assertThat(answer.status).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(answer.reached).isFalse();
    }

    @Test
    void anotherSiblingOfAPublicPathStillNeedsAToken() {
        assertThat(call("/api/v1/auth/register-preview").status).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void anOrdinaryRouteStillNeedsAToken() {
        assertThat(call("/account-service/api/v1/accounts/1").status).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void healthAndInfoAreOpenButNothingElseUnderActuator() {
        assertThat(call("/account-service/actuator/health").status).isNull();
        assertThat(call("/actuator/info").status).isNull();
        assertThat(call("/actuator/env").status).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(call("/actuator/health-details").status).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private Answer call(String path) {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path).build());
        AtomicBoolean reached = new AtomicBoolean(false);
        GatewayFilterChain chain = new GatewayFilterChain() {
            @Override
            public Mono<Void> filter(ServerWebExchange filtered) {
                reached.set(true);
                return Mono.empty();
            }
        };
        filter.filter(exchange, chain).block();
        return new Answer(exchange.getResponse().getStatusCode(), reached.get());
    }

    private record Answer(HttpStatusCode status, boolean reached) {
    }
}
