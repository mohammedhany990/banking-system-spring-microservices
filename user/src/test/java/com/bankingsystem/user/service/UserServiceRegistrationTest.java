package com.bankingsystem.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.user.client.CustomerClient;
import com.bankingsystem.user.config.JwtService;
import com.bankingsystem.user.dto.CustomerDto;
import com.bankingsystem.user.dto.RegisterRequest;
import com.bankingsystem.user.exception.CustomerProfileUnavailableException;
import com.bankingsystem.user.repository.UserRepository;

import feign.FeignException;

/**
 * A service that has just started is not in the load balancer yet, so a registration that arrives
 * in that first minute is refused before the call ever leaves the user service. That refusal is
 * worth another attempt; a refusal that arrived from the customer service itself is not.
 */
class UserServiceRegistrationTest {

    private final UserRepository users = mock(UserRepository.class);
    private final CustomerClient customers = mock(CustomerClient.class);
    private final EmailVerificationService verification = mock(EmailVerificationService.class);
    private final RefreshTokenService refreshTokens = mock(RefreshTokenService.class);
    private final JwtService jwt = mock(JwtService.class);

    private final UserService service = new UserService(users, jwt,
            mock(BCryptPasswordEncoder.class), mock(AuthenticationManager.class),
            refreshTokens, mock(SessionService.class), mock(SignInHistory.class),
            mock(SecurityNotice.class), mock(TotpService.class), mock(TotpSecretCipher.class),
            customers, mock(AuditService.class), mock(SignInThrottle.class), mock(TotpReplayGuard.class),
            verification);

    @org.junit.jupiter.api.BeforeEach
    void aConfirmationCodeGoesOut() {
        when(verification.issue(any(), any(), any())).thenReturn(new EmailVerificationService.Issued(true,
                java.time.Duration.ofMinutes(10), java.time.Duration.ofSeconds(60)));
    }

    private static final RegisterRequest REGISTRATION = RegisterRequest.builder()
            .fullName("Ci Smoke")
            .email("ci@example.com")
            .password("Passw0rd!123")
            .build();

    @Test
    void aNewAccountGetsACodeAndNoSession() {
        when(users.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(users.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(users.save(any())).thenAnswer(call -> call.getArgument(0));
        doReturn(profileCreated(7L)).when(customers).createCustomer(any());
        var response = service.register(REGISTRATION);

        assertTrue(response.isVerificationRequired());
        assertTrue(response.isCodeSent());
        assertEquals(600, response.getCodeExpiresInSeconds());
        assertEquals(60, response.getResendAfterSeconds());
        assertEquals("ci@example.com", response.getEmail());
        verify(verification).issue(any(), any(), any());
        verify(refreshTokens, never()).issue(any(), any());
        verify(jwt, never()).generateAccessToken(any(), any());
    }

    @Test
    void anAccountIsCreatedUnconfirmed() {
        when(users.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(users.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(users.save(any())).thenAnswer(call -> call.getArgument(0));
        doReturn(profileCreated(7L)).when(customers).createCustomer(any());
        service.register(REGISTRATION);

        org.mockito.ArgumentCaptor<com.bankingsystem.user.entity.User> saved =
                org.mockito.ArgumentCaptor.forClass(com.bankingsystem.user.entity.User.class);
        verify(users, org.mockito.Mockito.atLeastOnce()).save(saved.capture());
        assertFalse(saved.getAllValues().get(saved.getAllValues().size() - 1).isEmailVerified());
    }

    @Test
    void aCustomerServiceThatIsNotRegisteredYetIsAskedAgain() {
        when(users.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(users.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(users.save(any())).thenAnswer(call -> call.getArgument(0));
        doThrow(mock(FeignException.ServiceUnavailable.class))
                .doThrow(mock(FeignException.ServiceUnavailable.class))
                .doReturn(profileCreated(7L))
                .when(customers).createCustomer(any());

        service.register(REGISTRATION);

        verify(customers, times(3)).createCustomer(any());
    }

    @Test
    void aProfileThatNeverArrivesRefusesTheRegistrationAndSaysToTryAgain() {
        when(users.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(users.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        doThrow(mock(FeignException.ServiceUnavailable.class)).when(customers).createCustomer(any());

        CustomerProfileUnavailableException failure =
                assertThrows(CustomerProfileUnavailableException.class, () -> service.register(REGISTRATION));

        assertEquals(503, failure.getStatus().value());
        assertEquals("SERVICE_UNAVAILABLE", failure.getCode());
        verify(customers, times(4)).createCustomer(any());
    }

    @Test
    void aRefusalFromTheCustomerServiceItselfIsNotRepeated() {
        when(users.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(users.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        doThrow(mock(FeignException.InternalServerError.class)).when(customers).createCustomer(any());

        assertThrows(CustomerProfileUnavailableException.class, () -> service.register(REGISTRATION));

        verify(customers, times(1)).createCustomer(any());
    }

    private ApiResponse<CustomerDto> profileCreated(Long id) {
        return ApiResponse.<CustomerDto>builder()
                .success(true)
                .data(CustomerDto.builder().id(id).build())
                .build();
    }
}
