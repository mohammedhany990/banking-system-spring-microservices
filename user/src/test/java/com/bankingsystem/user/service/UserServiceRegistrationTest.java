package com.bankingsystem.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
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

    private final UserService service = new UserService(users, mock(JwtService.class),
            mock(BCryptPasswordEncoder.class), mock(AuthenticationManager.class),
            mock(RefreshTokenService.class), mock(SessionService.class), mock(SignInHistory.class),
            mock(SecurityNotice.class), mock(TotpService.class), mock(TotpSecretCipher.class),
            customers, mock(AuditService.class), mock(SignInThrottle.class), mock(TotpReplayGuard.class));

    private static final RegisterRequest REGISTRATION = RegisterRequest.builder()
            .fullName("Ci Smoke")
            .email("ci@example.com")
            .password("Passw0rd!123")
            .build();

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
