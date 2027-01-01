package com.bankingsystem.contract;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WorldPolicyTest {

    private static final String OPERATOR = WorldPolicy.OPERATOR_ROLE;
    private static final String CUSTOMER = WorldPolicy.CUSTOMER_ROLE;
    private static final String SERVICE = WorldPolicy.SERVICE_ROLE;

    @Test
    void aCustomerTokenIsRefusedOnTheOperationsApi() {
        assertThat(WorldPolicy.refuses(CUSTOMER, "/admin-service/api/v1/admin/summary")).isTrue();
        assertThat(WorldPolicy.refuses(CUSTOMER, "/account-service/api/v1/admin/accounts/requests")).isTrue();
        assertThat(WorldPolicy.refuses(CUSTOMER, "/user-service/api/v1/admin/users")).isTrue();
    }

    @Test
    void anOperatorTokenIsRefusedOnTheCustomerApi() {
        assertThat(WorldPolicy.refuses(OPERATOR, "/account-service/api/v1/accounts/7")).isTrue();
        assertThat(WorldPolicy.refuses(OPERATOR, "/transaction-service/api/v1/transactions/transfer")).isTrue();
        assertThat(WorldPolicy.refuses(OPERATOR, "/notification-service/api/v1/notifications")).isTrue();
    }

    @Test
    void eachWorldReachesItsOwnApi() {
        assertThat(WorldPolicy.refuses(OPERATOR, "/admin-service/api/v1/admin/customers")).isFalse();
        assertThat(WorldPolicy.refuses(CUSTOMER, "/account-service/api/v1/accounts/7")).isFalse();
    }

    @Test
    void signInBelongsToBothWorlds() {
        assertThat(WorldPolicy.refuses(OPERATOR, "/user-service/api/v1/auth/me")).isFalse();
        assertThat(WorldPolicy.refuses(CUSTOMER, "/user-service/api/v1/auth/logout")).isFalse();
    }

    @Test
    void theBanksOwnWorkCrossesBothApis() {
        assertThat(WorldPolicy.refuses(SERVICE, "/account-service/api/v1/accounts/7")).isFalse();
        assertThat(WorldPolicy.refuses(SERVICE, "/admin-service/api/v1/admin/summary")).isFalse();
    }

    @Test
    void theBanksOwnInternalPathsAreForTheBankOnly() {
        assertThat(WorldPolicy.refuses(CUSTOMER, "/user-service/api/v1/internal/customers/4/email")).isTrue();
        assertThat(WorldPolicy.refuses(OPERATOR, "/user-service/api/v1/internal/customers/4/email")).isTrue();
        assertThat(WorldPolicy.refuses(SERVICE, "/user-service/api/v1/internal/customers/4/email")).isFalse();
        assertThat(WorldPolicy.refuses(CUSTOMER, "/transaction-service/api/v1/internal/transactions/withdraw")).isTrue();
        assertThat(WorldPolicy.refuses(OPERATOR, "/transaction-service/api/v1/internal/transactions/withdraw")).isTrue();
        assertThat(WorldPolicy.refuses(SERVICE, "/transaction-service/api/v1/internal/transactions/withdraw")).isFalse();
    }

    @Test
    void aPathOutsideTheApiIsNotGovernedByThisRule() {
        assertThat(WorldPolicy.refuses(OPERATOR, "/account-service/actuator/health")).isFalse();
        assertThat(WorldPolicy.refuses(CUSTOMER, "/account-service/actuator/prometheus")).isFalse();
    }

    @Test
    void aTokenWithNoRoleIsACustomerSession() {
        assertThat(WorldPolicy.worldOf(null)).isEqualTo(WorldPolicy.CUSTOMER_WORLD);
        assertThat(WorldPolicy.refuses(null, "/admin-service/api/v1/admin/summary")).isTrue();
    }

    @Test
    void eachDirectionCarriesItsOwnReadableRefusal() {
        assertThat(WorldPolicy.refusalCode(OPERATOR)).isEqualTo(WorldPolicy.CODE_OPERATOR_ON_CUSTOMER_API);
        assertThat(WorldPolicy.refusalCode(CUSTOMER)).isEqualTo(WorldPolicy.CODE_CUSTOMER_ON_OPERATOR_API);
        assertThat(WorldPolicy.refusalMessage(OPERATOR)).contains("customer API");
        assertThat(WorldPolicy.refusalMessage(CUSTOMER)).contains("operations API");
        assertThat(WorldPolicy.refusalMessage(CUSTOMER)).contains("operations console");
    }
}
