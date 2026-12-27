package com.bankingsystem.apigateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;

class EdgeExposureFilterTest {

    @Test
    void theApiDocumentationIsNotFoundAtTheEdgeByDefault() {
        Answer answer = call(new EdgeExposureFilter(false, false), "/account-service/v3/api-docs");

        assertThat(answer.status).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(answer.reached).isFalse();
    }

    @Test
    void swaggerUiIsNotFoundAtTheEdgeByDefault() {
        assertThat(call(new EdgeExposureFilter(false, false), "/user-service/swagger-ui/index.html").status)
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(call(new EdgeExposureFilter(false, false), "/user-service/swagger-ui.html").status)
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void theMetricsScrapeIsNotFoundAtTheEdgeByDefault() {
        assertThat(call(new EdgeExposureFilter(false, false), "/account-service/actuator/prometheus").status)
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void theGatewaysOwnMetricsAreNotFoundToo() {
        assertThat(call(new EdgeExposureFilter(false, false), "/actuator/prometheus").status)
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void anOrdinaryRouteIsUntouched() {
        Answer answer = call(new EdgeExposureFilter(false, false), "/account-service/api/v1/accounts/1");

        assertThat(answer.status).isNull();
        assertThat(answer.reached).isTrue();
        assertThat(answer.developerEndpoint).isFalse();
    }

    @Test
    void healthStaysOpenWhateverTheSwitchesSay() {
        Answer answer = call(new EdgeExposureFilter(false, false), "/account-service/actuator/health");

        assertThat(answer.status).isNull();
        assertThat(answer.reached).isTrue();
    }

    @Test
    void aSwitchedOnDocumentationPathIsCarriedAndMarked() {
        Answer answer = call(new EdgeExposureFilter(true, false), "/account-service/v3/api-docs");

        assertThat(answer.status).isNull();
        assertThat(answer.reached).isTrue();
        assertThat(answer.developerEndpoint).isTrue();
    }

    @Test
    void aSwitchedOnMetricsPathIsCarriedAndMarked() {
        Answer answer = call(new EdgeExposureFilter(false, true), "/account-service/actuator/prometheus");

        assertThat(answer.status).isNull();
        assertThat(answer.reached).isTrue();
        assertThat(answer.developerEndpoint).isTrue();
    }

    @Test
    void oneSwitchDoesNotOpenTheOther() {
        assertThat(call(new EdgeExposureFilter(true, false), "/account-service/actuator/prometheus").status)
                .isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(call(new EdgeExposureFilter(false, true), "/account-service/v3/api-docs").status)
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    private Answer call(EdgeExposureFilter filter, String path) {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path).build());
        AtomicBoolean reached = new AtomicBoolean(false);
        WebFilterChain chain = filtered -> {
            reached.set(true);
            return Mono.empty();
        };
        filter.filter(exchange, chain).block();
        return new Answer(
                exchange.getResponse().getStatusCode(),
                reached.get(),
                Boolean.TRUE.equals(exchange.getAttributes().get(EdgeExposureFilter.DEVELOPER_ENDPOINT)));
    }

    private record Answer(HttpStatusCode status, boolean reached, boolean developerEndpoint) {
    }
}
