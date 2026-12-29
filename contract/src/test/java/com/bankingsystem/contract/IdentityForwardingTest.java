package com.bankingsystem.contract;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class IdentityForwardingTest {

    @Test
    void aCallTheBankMakesOnItsOwnBehalfDoesNotCarryAPersonsToken() {
        assertThat(IdentityForwarding.forwardsPersonToken("account-service", IdentityForwarding.SERVICE_ROLE)).isFalse();
        assertThat(IdentityForwarding.forwardsPersonToken("customer-service", IdentityForwarding.SERVICE_ROLE)).isFalse();
    }

    @Test
    void aCallMadeForAPersonCarriesThatPersonsToken() {
        assertThat(IdentityForwarding.forwardsPersonToken("account-service", "CUSTOMER")).isTrue();
        assertThat(IdentityForwarding.forwardsPersonToken("account-service", "ADMIN")).isTrue();
        assertThat(IdentityForwarding.forwardsPersonToken("account-service", null)).isTrue();
    }

    @Test
    void aServiceRaisingANoticeForACustomerIsTheBankAndNotThePerson() {
        assertThat(IdentityForwarding.forwardsPersonToken("notification-service", "CUSTOMER")).isFalse();
        assertThat(IdentityForwarding.forwardsPersonToken("notification-service", "ADMIN")).isFalse();
        assertThat(IdentityForwarding.forwardsPersonToken("notification-service", null)).isFalse();
    }
}
