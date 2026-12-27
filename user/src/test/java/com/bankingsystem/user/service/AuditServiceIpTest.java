package com.bankingsystem.user.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AuditServiceIpTest {

    @Test
    void anAddressTheGatewayDecidedIsRecorded() {
        assertThat(AuditService.ipLiteral("203.0.113.9")).isEqualTo("203.0.113.9");
        assertThat(AuditService.ipLiteral("2001:db8::1")).isEqualTo("2001:db8:0:0:0:0:0:1");
    }

    @Test
    void aListOfAddressesIsNotAnAddress() {
        assertThat(AuditService.ipLiteral("203.0.113.9, 10.0.0.1")).isNull();
    }

    @Test
    void aNameIsNotAnAddress() {
        assertThat(AuditService.ipLiteral("attacker.example.com")).isNull();
        assertThat(AuditService.ipLiteral("localhost")).isNull();
    }

    @Test
    void anEmptyOrAbsurdValueIsNotAnAddress() {
        assertThat(AuditService.ipLiteral(null)).isNull();
        assertThat(AuditService.ipLiteral("   ")).isNull();
        assertThat(AuditService.ipLiteral("999.1.1.1")).isNull();
        assertThat(AuditService.ipLiteral("1.2.3")).isNull();
    }
}
