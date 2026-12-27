package com.bankingsystem.user.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import com.bankingsystem.user.entity.Role;
import com.bankingsystem.user.entity.User;

class JwtServiceTest {

    @Test
    void refusesStartupWithoutSecretOutsideDevMode() {
        assertThrows(IllegalStateException.class, () -> new JwtService("", 900000L, false));
        assertThrows(IllegalStateException.class, () -> new JwtService("short", 900000L, false));
    }

    @Test
    void devModeAllowsMissingSecret() {
        new JwtService("", 900000L, true);
    }

    @Test
    void roundTripsClaims() {
        JwtService jwt = new JwtService("test-secret-test-secret-test-secret-123456", 900000L, false);
        User user = User.builder().id(7L).username("mohammed").role(Role.CUSTOMER).customerId(42L).build();
        var claims = jwt.parse(jwt.generateAccessToken(user, 99L));
        assertEquals("mohammed", claims.getSubject());
        assertEquals(7, claims.get("uid", Integer.class));
        assertEquals(42, claims.get("cid", Integer.class));
        assertEquals("CUSTOMER", claims.get("role", String.class));
        assertEquals(99, claims.get("sid", Integer.class));
    }
}
