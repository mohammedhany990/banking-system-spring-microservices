package com.bankingsystem.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.bankingsystem.user.client.EmailVerificationNotificationClient;
import com.bankingsystem.user.dto.EmailVerificationEmailRequest;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.exception.EmailAlreadyVerifiedException;
import com.bankingsystem.user.exception.EmailVerificationAttemptsExceededException;
import com.bankingsystem.user.exception.EmailVerificationCodeExpiredException;
import com.bankingsystem.user.exception.EmailVerificationCodeInvalidException;
import com.bankingsystem.user.exception.EmailVerificationNotSentException;
import com.bankingsystem.user.exception.EmailVerificationResendTooSoonException;
import com.bankingsystem.user.exception.EmailVerificationThrottledException;
import com.bankingsystem.user.repository.UserRepository;

class EmailVerificationServiceTest {

    private static final String JWT_SECRET = "a-long-enough-secret-for-the-tests-only-0123456789";
    private static final String NOTIFICATION_TOKEN = "a-long-enough-notification-token-for-tests-01";
    private static final String EMAIL = "journey@example.com";
    private static final String IP = "203.0.113.9";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-29T00:00:00Z"));
    private final InMemoryLoginAttemptStore store = new InMemoryLoginAttemptStore(clock);
    private final UserRepository users = mock(UserRepository.class);
    private final EmailVerificationNotificationClient client = mock(EmailVerificationNotificationClient.class);

    private final User account = User.builder()
            .id(9L)
            .username(EMAIL)
            .email(EMAIL)
            .customerId(42L)
            .build();

    private EmailVerificationService service;

    @BeforeEach
    void theAccountIsWaitingForItsCode() {
        service = serviceWith(5, 10, 30, 20);
        when(users.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(account));
    }

    private EmailVerificationService serviceWith(int attemptsPerCode, int userAttempts, int networkAttempts,
            int networkSends) {
        return new EmailVerificationService(store, users, client, clock, JWT_SECRET, NOTIFICATION_TOKEN,
                Duration.ofMinutes(10), Duration.ofSeconds(60), attemptsPerCode, userAttempts, Duration.ofMinutes(15),
                networkAttempts, Duration.ofMinutes(15), networkSends, Duration.ofHours(1));
    }

    @Test
    void aCodeIsSentAndKeptOnlyAsAHash() {
        EmailVerificationService.Issued issued = service.issue(account, "en", IP);

        assertTrue(issued.codeSent());
        String code = sentCode();
        assertEquals(6, code.length());
        String stored = store.recall(EmailVerificationService.CODE_KEY + 9L);
        assertNotNull(stored);
        assertFalse(stored.contains(code));
        assertEquals(1, store.count(EmailVerificationService.NETWORK_SENDS_KEY + IP));
    }

    @Test
    void theEmailIsWrittenInTheLanguageTheReaderChose() {
        service.issue(account, "ar", IP);

        ArgumentCaptor<EmailVerificationEmailRequest> sent = ArgumentCaptor.forClass(EmailVerificationEmailRequest.class);
        verify(client).sendVerificationCode(any(), sent.capture());
        assertEquals("ar", sent.getValue().getLanguage());
        assertEquals(EMAIL, sent.getValue().getRecipientEmail());
        assertEquals(42L, sent.getValue().getCustomerId());
    }

    @Test
    void theRightCodeVerifiesTheAddress() {
        service.issue(account, "en", IP);

        User verified = service.consume(EMAIL, sentCode(), IP);

        assertEquals(9L, verified.getId());
        assertNull(store.recall(EmailVerificationService.CODE_KEY + 9L));
        assertNull(store.recall(EmailVerificationService.RESEND_KEY + 9L));
    }

    @Test
    void aWrongCodeIsRefusedAndCounted() {
        service.issue(account, "en", IP);

        assertThrows(EmailVerificationCodeInvalidException.class, () -> service.consume(EMAIL, "000000", IP));
        assertEquals(1, store.count(EmailVerificationService.CODE_ATTEMPTS_KEY + 9L));
        assertEquals(1, store.count(EmailVerificationService.USER_ATTEMPTS_KEY + 9L));
        assertEquals(1, store.count(EmailVerificationService.NETWORK_ATTEMPTS_KEY + IP));
    }

    @Test
    void aCodeStopsBeingAcceptedAfterFiveWrongGuesses() {
        service = serviceWith(3, 10, 30, 20);
        service.issue(account, "en", IP);
        String right = sentCode();

        assertThrows(EmailVerificationCodeInvalidException.class, () -> service.consume(EMAIL, "000000", IP));
        assertThrows(EmailVerificationCodeInvalidException.class, () -> service.consume(EMAIL, "000001", IP));
        assertThrows(EmailVerificationAttemptsExceededException.class, () -> service.consume(EMAIL, "000002", IP));

        assertThrows(EmailVerificationCodeExpiredException.class, () -> service.consume(EMAIL, right, IP));
        assertNull(store.recall(EmailVerificationService.RESEND_KEY + 9L));
    }

    @Test
    void anExpiredCodeIsRefused() {
        service.issue(account, "en", IP);
        String code = sentCode();

        clock.advance(Duration.ofMinutes(11));

        assertThrows(EmailVerificationCodeExpiredException.class, () -> service.consume(EMAIL, code, IP));
    }

    @Test
    void aSecondCodeReplacesTheFirst() {
        service.issue(account, "en", IP);
        String first = sentCode();

        clock.advance(Duration.ofSeconds(61));
        service.issue(account, "en", IP);
        String second = sentCode();

        assertFalse(first.equals(second));
        assertThrows(EmailVerificationCodeInvalidException.class, () -> service.consume(EMAIL, first, IP));
        assertEquals(9L, service.consume(EMAIL, second, IP).getId());
    }

    @Test
    void aResendWaitsOutItsCooldown() {
        service.issue(account, "en", IP);

        assertThrows(EmailVerificationResendTooSoonException.class, () -> service.resend(EMAIL, "en", IP));

        clock.advance(Duration.ofSeconds(61));
        assertTrue(service.resend(EMAIL, "en", IP).codeSent());
    }

    @Test
    void aResendForAnAddressThatIsAlreadyConfirmedSendsNothing() {
        account.setEmailVerified(true);

        EmailVerificationService.Issued issued = service.resend(EMAIL, "en", IP);

        assertFalse(issued.codeSent());
        verify(client, never()).sendVerificationCode(any(), any());
    }

    @Test
    void anAddressNobodyUsesIsAnsweredLikeAWrongCode() {
        when(users.findByEmailIgnoreCase("ghost@example.com")).thenReturn(Optional.empty());

        assertThrows(EmailVerificationCodeInvalidException.class,
                () -> service.consume("ghost@example.com", "123456", IP));
    }

    @Test
    void aConfirmedAddressIsNotConfirmedTwice() {
        account.setEmailVerified(true);

        assertThrows(EmailAlreadyVerifiedException.class, () -> service.consume(EMAIL, "123456", IP));
    }

    @Test
    void oneAddressCannotGuessForever() {
        service = serviceWith(5, 10, 3, 20);
        service.issue(account, "en", IP);

        assertThrows(EmailVerificationCodeInvalidException.class, () -> service.consume(EMAIL, "000000", IP));
        assertThrows(EmailVerificationCodeInvalidException.class, () -> service.consume(EMAIL, "000001", IP));
        assertThrows(EmailVerificationCodeInvalidException.class, () -> service.consume(EMAIL, "000002", IP));

        assertThrows(EmailVerificationThrottledException.class, () -> service.consume(EMAIL, sentCode(), IP));
    }

    @Test
    void aCodeThatCouldNotBeSentIsNotLeftBehind() {
        doThrow(new RuntimeException("notification service down"))
                .when(client).sendVerificationCode(any(), any());

        assertThrows(EmailVerificationNotSentException.class, () -> service.issue(account, "en", IP));

        assertNull(store.recall(EmailVerificationService.CODE_KEY + 9L));
        assertNull(store.recall(EmailVerificationService.RESEND_KEY + 9L));
    }

    @Test
    void oneAddressCannotAskForCodeAfterCode() {
        service = serviceWith(5, 10, 30, 2);

        service.issue(account, "en", IP);
        clock.advance(Duration.ofSeconds(61));
        service.issue(account, "en", IP);
        clock.advance(Duration.ofSeconds(61));

        assertThrows(EmailVerificationThrottledException.class, () -> service.issue(account, "en", IP));
    }

    private String sentCode() {
        ArgumentCaptor<EmailVerificationEmailRequest> sent = ArgumentCaptor.forClass(EmailVerificationEmailRequest.class);
        verify(client, org.mockito.Mockito.atLeastOnce()).sendVerificationCode(any(), sent.capture());
        return sent.getValue().getCode();
    }
}
