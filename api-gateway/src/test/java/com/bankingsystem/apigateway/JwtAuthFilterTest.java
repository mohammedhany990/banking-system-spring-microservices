package com.bankingsystem.apigateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import reactor.core.publisher.Mono;

class JwtAuthFilterTest {

    private static final String SECRET = "test-secret-key-0123456789abcdef0123456789";

    private final JwtAuthFilter filter = new JwtAuthFilter(SECRET);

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

    @Test
    void theApiDocumentationAndTheMetricsScrapeAreNotOpenToAnAnonymousCaller() {
        assertThat(call("/account-service/v3/api-docs").status).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(call("/user-service/swagger-ui/index.html").status).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(call("/account-service/actuator/prometheus").status).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(call("/actuator/prometheus").status).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void aDeveloperEndpointTheExposureFilterSwitchedOnIsCarriedWithoutAToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/account-service/v3/api-docs").build());
        exchange.getAttributes().put(EdgeExposureFilter.DEVELOPER_ENDPOINT, Boolean.TRUE);
        AtomicBoolean reached = new AtomicBoolean(false);

        filter.filter(exchange, filtered -> {
            reached.set(true);
            return Mono.empty();
        }).block();

        assertThat(reached).isTrue();
    }

    @Test
    void theTwoFiltersTogetherKeepTheDocumentationClosedByDefault() {
        EdgeExposureFilter exposure = new EdgeExposureFilter(false, false);
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/account-service/v3/api-docs").build());
        AtomicBoolean reached = new AtomicBoolean(false);
        GatewayFilterChain downstream = filtered -> {
            reached.set(true);
            return Mono.empty();
        };

        exposure.filter(exchange, exposed -> filter.filter(exposed, downstream)).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(reached).isFalse();
    }

    @Test
    void anOutsideCallerCannotClaimToBeTheBankOnAPublicPath() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/user-service/api/v1/auth/register")
                .header("X-Internal-Service-Token", "a guess")
                .build();

        assertThat(forwardedHeaders(MockServerWebExchange.from(request)))
                .doesNotContainKey("X-Internal-Service-Token");
    }

    @Test
    void aSignedInCallerCannotClaimToBeTheBankEither() {
        String token = Jwts.builder()
                .subject("journey")
                .expiration(Date.from(Instant.now().plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
        MockServerHttpRequest request = MockServerHttpRequest.get("/account-service/api/v1/accounts/1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-Internal-Service-Token", "a guess")
                .build();

        assertThat(forwardedHeaders(MockServerWebExchange.from(request)))
                .doesNotContainKey("X-Internal-Service-Token");
    }

    @Test
    void anOutsideCallerCarryingTheBanksOwnHeaderIsRefusedOnABankOnlyPath() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/account-service/api/v1/accounts/1/internal-owner")
                .header("X-Internal-Service-Token", "the-banks-own-secret")
                .build());
        AtomicBoolean reached = new AtomicBoolean(false);

        filter.filter(exchange, filtered -> {
            reached.set(true);
            return Mono.empty();
        }).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(reached).isFalse();
    }

    @Test
    void aCustomerCarryingTheBanksOwnHeaderDoesNotBecomeTheBank() {
        MockServerHttpRequest request = MockServerHttpRequest
                .get("/account-service/api/v1/accounts/1/internal-owner")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenWithRole("CUSTOMER"))
                .header("X-Internal-Service-Token", "the-banks-own-secret")
                .build();

        assertThat(forwardedHeaders(MockServerWebExchange.from(request)))
                .doesNotContainKey("X-Internal-Service-Token");
    }

    @Test
    void aCustomerTokenIsRefusedOnAnOperatorRoute() {
        Answer answer = call("/admin-service/api/v1/admin/summary", tokenWithRole("CUSTOMER"));

        assertThat(answer.status).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(answer.reached).isFalse();
    }

    @Test
    void anOperatorTokenIsRefusedOnACustomerRoute() {
        Answer answer = call("/account-service/api/v1/accounts/1", tokenWithRole("ADMIN"));

        assertThat(answer.status).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(answer.reached).isFalse();
    }

    @Test
    void anOperatorTokenReachesTheOperatorRoute() {
        Answer answer = call("/admin-service/api/v1/admin/summary", tokenWithRole("ADMIN"));

        assertThat(answer.status).isNull();
        assertThat(answer.reached).isTrue();
    }

    @Test
    void aCustomerTokenReachesTheCustomerRoute() {
        Answer answer = call("/account-service/api/v1/accounts/1", tokenWithRole("CUSTOMER"));

        assertThat(answer.status).isNull();
        assertThat(answer.reached).isTrue();
    }

    @Test
    void bothWorldsReachSignIn() {
        assertThat(call("/user-service/api/v1/auth/me", tokenWithRole("ADMIN")).reached).isTrue();
        assertThat(call("/user-service/api/v1/auth/me", tokenWithRole("CUSTOMER")).reached).isTrue();
    }

    @Test
    void theRefusalSaysWhichWorldTheSessionBelongsTo() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/account-service/api/v1/accounts/1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenWithRole("ADMIN"))
                .build());

        filter.filter(exchange, filtered -> Mono.empty()).block();

        assertThat(exchange.getResponse().getBodyAsString().block())
                .contains("OPERATOR_SESSION_ON_CUSTOMER_API")
                .contains("customer API");
    }

    private String tokenWithRole(String role) {
        return Jwts.builder()
                .subject("world")
                .claim("role", role)
                .expiration(Date.from(Instant.now().plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    private HttpHeaders forwardedHeaders(MockServerWebExchange exchange) {
        HttpHeaders[] seen = new HttpHeaders[1];
        GatewayFilterChain chain = filtered -> {
            seen[0] = filtered.getRequest().getHeaders();
            return Mono.empty();
        };
        filter.filter(exchange, chain).block();
        return seen[0];
    }

    private Answer call(String path) {
        return call(path, null);
    }

    private Answer call(String path, String token) {
        MockServerHttpRequest request = token == null
                ? MockServerHttpRequest.get(path).build()
                : MockServerHttpRequest.get(path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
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
