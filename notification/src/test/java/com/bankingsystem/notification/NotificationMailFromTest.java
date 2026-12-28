package com.bankingsystem.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import com.bankingsystem.notification.dto.NotificationDto;
import com.bankingsystem.notification.email.BankEmailTemplate;
import com.bankingsystem.notification.email.EmailLanguage;
import com.bankingsystem.notification.email.RecipientLanguage;
import com.bankingsystem.notification.entity.NotificationType;
import com.bankingsystem.notification.service.NotificationDeliveryService;

import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

class NotificationMailFromTest {

    private JavaMailSender mailSender;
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

        RecipientLanguage language = mock(RecipientLanguage.class);
        when(language.of(any())).thenReturn(EmailLanguage.EN);
        delivery = new NotificationDeliveryService(mailSender, language, new BankEmailTemplate());
        ReflectionTestUtils.setField(delivery, "emailEnabled", true);
    }

    private NotificationDto notification() {
        return NotificationDto.builder()
                .customerId(1L)
                .customerEmail("customer@example.com")
                .title("Your statement is ready")
                .message("Open the app to read it")
                .type(NotificationType.GENERAL)
                .build();
    }

    private String asSent() throws Exception {
        sent.saveChanges();
        ByteArrayOutputStream wire = new ByteArrayOutputStream();
        sent.writeTo(wire);
        return wire.toString(StandardCharsets.UTF_8);
    }

    @Test
    void theConfiguredFromAddressIsTheOneOnTheMessage() throws Exception {
        ReflectionTestUtils.setField(delivery, "mailFrom", "hany.bank@gmail.com");
        ReflectionTestUtils.setField(delivery, "mailUsername", "someone.else@gmail.com");

        delivery.sendNotification(notification());

        assertEquals("hany.bank@gmail.com", ((InternetAddress) sent.getFrom()[0]).getAddress());
        assertTrue(asSent().contains("From: hany.bank@gmail.com"));
    }

    @Test
    void withoutAFromAddressTheOneHeSignsInWithIsUsed() throws Exception {
        ReflectionTestUtils.setField(delivery, "mailFrom", "");
        ReflectionTestUtils.setField(delivery, "mailUsername", "hany.bank@gmail.com");

        delivery.sendNotification(notification());

        assertEquals("hany.bank@gmail.com", ((InternetAddress) sent.getFrom()[0]).getAddress());
    }

    @Test
    void theShippedConfigurationFeedsMailFromToThePropertyTheServiceReads() throws Exception {
        List<PropertySource<?>> loaded = new YamlPropertySourceLoader()
                .load("defaults", new ClassPathResource("defaults.yml"));

        StandardEnvironment withFrom = new StandardEnvironment();
        withFrom.getPropertySources().addFirst(
                new MapPropertySource("test", Map.of("MAIL_FROM", "hany.bank@gmail.com")));
        loaded.forEach(source -> withFrom.getPropertySources().addLast(source));

        assertEquals("hany.bank@gmail.com", withFrom.getProperty("notification.mail-from"));

        StandardEnvironment withoutFrom = new StandardEnvironment();
        withoutFrom.getPropertySources().remove("systemEnvironment");
        loaded.forEach(source -> withoutFrom.getPropertySources().addLast(source));

        assertEquals("", withoutFrom.getProperty("notification.mail-from"));
    }

    @Test
    void withNeitherSetNothingIsAddedSoMailhogKeepsWorking() throws Exception {
        ReflectionTestUtils.setField(delivery, "mailFrom", "");
        ReflectionTestUtils.setField(delivery, "mailUsername", "");

        delivery.sendNotification(notification());

        assertNull(sent.getHeader("From"));
        assertEquals("customer@example.com", ((InternetAddress) sent.getAllRecipients()[0]).getAddress());
    }
}
