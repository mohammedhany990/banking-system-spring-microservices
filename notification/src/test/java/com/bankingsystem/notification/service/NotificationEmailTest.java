package com.bankingsystem.notification.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import com.bankingsystem.notification.dto.NotificationDto;
import com.bankingsystem.notification.email.BankEmailTemplate;
import com.bankingsystem.notification.email.EmailLanguage;
import com.bankingsystem.notification.email.EmailMessage;
import com.bankingsystem.notification.email.RecipientLanguage;
import com.bankingsystem.notification.entity.NotificationType;

import jakarta.mail.BodyPart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;

/**
 * What actually leaves the bank, message by message.
 *
 * <p>The notification goes in, the message the mail server would have sent is captured, and the
 * body is read back: every message the bank sends carries the one template's markers, a message
 * with a code carries that code in the box, and a customer who reads the bank in Arabic gets a
 * message written in Arabic rather than the English one relabelled.
 */
class NotificationEmailTest {

    private static final Pattern ARABIC = Pattern.compile("\\p{InArabic}");
    private static final String CODE = "483920";

    private JavaMailSender mailSender;
    private RecipientLanguage recipientLanguage;
    private NotificationDeliveryService delivery;
    private MimeMessage sent;

    @BeforeEach
    void setUp() {
        mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage())
                .thenAnswer(call -> new MimeMessage(Session.getInstance(new Properties())));
        doAnswer(call -> {
            sent = call.getArgument(0);
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        recipientLanguage = mock(RecipientLanguage.class);
        when(recipientLanguage.of(any())).thenReturn(EmailLanguage.EN);

        delivery = new NotificationDeliveryService(mailSender, recipientLanguage, new BankEmailTemplate());
        ReflectionTestUtils.setField(delivery, "emailEnabled", true);
    }

    private Map<String, String> params() {
        Map<String, String> params = new HashMap<>();
        params.put(EmailMessage.CODE, CODE);
        params.put(EmailMessage.AMOUNT, "1250.00 EGP");
        params.put(EmailMessage.NAME, "Mohammed");
        params.put(EmailMessage.ACCOUNT_NUMBER, "1000234567");
        params.put(EmailMessage.BALANCE, "0.00 EGP");
        params.put(EmailMessage.DEVICE, "iPhone 15 · Safari");
        params.put(EmailMessage.LOCATION, "Cairo, EG");
        params.put(EmailMessage.COUNT, "3");
        return params;
    }

    /** The notification as the sending service raises it: its entry, its facts, its language. */
    private NotificationDto notification(EmailMessage message, String language) {
        Map<String, String> params = params();
        return NotificationDto.builder()
                .customerId(1L)
                .customerEmail("customer@example.com")
                .title(message.title(EmailLanguage.EN, params))
                .message(message.carriesCode() ? CODE : "Composed by the sending service")
                .type(NotificationType.SECURITY)
                .template(message.name())
                .params(params)
                .language(language)
                .build();
    }

    private String html() throws Exception {
        return html(sent.getContent());
    }

    /** The html part, wherever the mail builder nested it. */
    private String html(Object content) throws Exception {
        if (content instanceof MimeMultipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                BodyPart part = multipart.getBodyPart(i);
                Object nested = part.getContent();
                if (part.getContentType().toLowerCase().contains("text/html")) {
                    return nested.toString();
                }
                String deeper = html(nested);
                if (!deeper.isEmpty()) {
                    return deeper;
                }
            }
            return "";
        }
        return content == null ? "" : content.toString();
    }

    @ParameterizedTest
    @EnumSource(value = EmailMessage.class, names = "GENERIC", mode = EnumSource.Mode.EXCLUDE)
    void everyMessageTypeLeavesInTheOneTemplate(EmailMessage message) throws Exception {
        delivery.sendNotification(notification(message, "en"));
        String body = html();

        assertTrue(body.contains(BankEmailTemplate.MARKER + "=\"1\""), message + ": no template marker");
        assertTrue(body.contains(BankEmailTemplate.MARKER + "-brand=\"hany-bank\""), message + ": no brand");
        assertTrue(body.contains("data-email-title=\"1\""), message + ": no title");
        assertTrue(body.contains("data-email-footer=\"1\""), message + ": no footer");
        assertTrue(body.contains("dir=\"ltr\""), message + ": not left to right in English");
        assertFalse(ARABIC.matcher(body).find(), message + ": an English email with Arabic in it");
    }

    @ParameterizedTest
    @EnumSource(value = EmailMessage.class, names = "GENERIC", mode = EnumSource.Mode.EXCLUDE)
    void aMessageWithACodeCarriesThatCodeInItsBox(EmailMessage message) throws Exception {
        delivery.sendNotification(notification(message, "en"));
        String body = html();

        if (message.carriesCode()) {
            assertTrue(body.contains("data-email-code=\"1\""), message + ": no code box");
            assertTrue(body.contains(">" + CODE + "</div>"), message + ": the code is not in the box");
        } else {
            assertFalse(body.contains("data-email-code"), message + ": a code box on a message with no code");
        }
    }

    @ParameterizedTest
    @EnumSource(value = EmailMessage.class, names = "GENERIC", mode = EnumSource.Mode.EXCLUDE)
    void everyMessageTypeReadsInArabicForAnArabicCustomer(EmailMessage message) throws Exception {
        delivery.sendNotification(notification(message, "ar"));
        String body = html();

        assertTrue(body.contains("dir=\"rtl\""), message + ": the Arabic email is not right to left");
        assertTrue(body.contains("lang=\"ar\""), message + ": the Arabic email is not marked Arabic");
        assertTrue(ARABIC.matcher(body).find(), message + ": the Arabic email has no Arabic in it");
        assertFalse(body.contains(message.body(EmailLanguage.EN, params()).get(0)),
                message + ": the Arabic email fell back to the English message");
        assertTrue(sent.getSubject().startsWith("بنك هاني"), message + ": the subject is not in Arabic");
    }

    @Test
    void anArabicCustomerIsWrittenToInArabicWithoutTheSenderKnowingIt() throws Exception {
        when(recipientLanguage.of(1L)).thenReturn(EmailLanguage.AR);

        delivery.sendNotification(notification(EmailMessage.TRANSFER_CODE, null));

        String body = html();
        assertTrue(body.contains("dir=\"rtl\""));
        assertTrue(body.contains("data-email-code=\"1\""));
        assertTrue(body.contains(">" + CODE + "</div>"));
        assertTrue(body.contains("1250.00 EGP"), "the amount is missing");
        assertTrue(body.contains("unicode-bidi:isolate"), "the amount and code are not isolated inside Arabic");
    }

    @Test
    void anEnglishCustomerIsWrittenToInEnglish() throws Exception {
        delivery.sendNotification(notification(EmailMessage.PASSWORD_RESET, null));

        assertTrue(html().contains("Use this code to reset your Hany Bank password"));
        assertEquals("Hany Bank: Reset your Hany Bank password", sent.getSubject());
    }

    @Test
    void aMessageTheCatalogueDoesNotKnowStillLeavesInTheShell() throws Exception {
        NotificationDto composed = NotificationDto.builder()
                .customerId(1L)
                .customerEmail("customer@example.com")
                .title("Your statement is ready")
                .message("Open the app to read it")
                .type(NotificationType.GENERAL)
                .language("en")
                .build();

        delivery.sendNotification(composed);

        String body = html();
        assertTrue(body.contains(BankEmailTemplate.MARKER + "=\"1\""));
        assertTrue(body.contains("Your statement is ready"));
        assertTrue(body.contains("Open the app to read it"));
        assertEquals("Hany Bank: Your statement is ready", sent.getSubject());
    }
}
