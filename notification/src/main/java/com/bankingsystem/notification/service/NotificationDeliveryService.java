package com.bankingsystem.notification.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.bankingsystem.notification.dto.NotificationDto;
import com.bankingsystem.notification.email.BankEmailTemplate;
import com.bankingsystem.notification.email.EmailLanguage;
import com.bankingsystem.notification.email.EmailMessage;
import com.bankingsystem.notification.email.EmailText;
import com.bankingsystem.notification.email.RecipientLanguage;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Turns one notification into the one email the bank sends.
 *
 * <p>Every message goes through {@link BankEmailTemplate}, in the language of the customer it is
 * addressed to, and a message that carries a code gets that code in its own box. What the sender
 * composed stays the customer's in-app message; the email is the same message in the shell.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class NotificationDeliveryService {

    private final JavaMailSender mailSender;
    private final RecipientLanguage recipientLanguage;
    private final BankEmailTemplate emailTemplate;

    @Value("${notification.email-enabled:false}")
    private boolean emailEnabled;

    @Value("${notification.mail-from:}")
    private String mailFrom;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    public boolean isEmailEnabled() {
        return emailEnabled;
    }

    public void sendNotification(NotificationDto notificationDto) {
        if (!emailEnabled) {
            log.info("Email delivery disabled; stored in-app notification {} for customer {}",
                    notificationDto.getType(), notificationDto.getCustomerId());
            return;
        }
        sendEmail(notificationDto);
    }

    private void sendEmail(NotificationDto notificationDto) {
        EmailLanguage language = languageOf(notificationDto);
        EmailMessage message = EmailMessage.from(notificationDto.getTemplate());
        Map<String, String> params = notificationDto.getParams() == null ? Map.of() : notificationDto.getParams();

        String title = message == EmailMessage.GENERIC
                ? genericTitle(language, notificationDto)
                : message.title(language, params);
        List<String> paragraphs = message == EmailMessage.GENERIC
                ? genericBody(language, notificationDto)
                : message.body(language, params);
        String code = message.carriesCode() ? codeOf(notificationDto, params) : null;

        String html = emailTemplate.render(language, title, paragraphs, code,
                message.codeLabel(language), message.note(language, params));

        try {
            MimeMessage mime = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");
            helper.setTo(notificationDto.getCustomerEmail());
            String from = StringUtils.hasText(mailFrom) ? mailFrom : mailUsername;
            if (StringUtils.hasText(from)) {
                helper.setFrom(from);
            }
            helper.setSubject(subject(language, title));
            helper.setText(html, true);
            mailSender.send(mime);
            log.info("Sent {} email to customer {} in {}",
                    notificationDto.getType(), notificationDto.getCustomerId(), language.code());
        } catch (MailException | MessagingException e) {
            throw new RuntimeException("Email sending failed for customer " + notificationDto.getCustomerId(), e);
        }
    }

    /** The customer's own language, unless the sender already knew it and said so. */
    private EmailLanguage languageOf(NotificationDto notificationDto) {
        if (StringUtils.hasText(notificationDto.getLanguage())) {
            return EmailLanguage.from(notificationDto.getLanguage());
        }
        return recipientLanguage.of(notificationDto.getCustomerId());
    }

    private String subject(EmailLanguage language, String title) {
        String brand = language.isArabic() ? "بنك هاني" : "Hany Bank";
        return title == null || title.isBlank() ? brand : brand + ": " + title;
    }

    /** A message no entry describes keeps the sender's own heading. */
    private String genericTitle(EmailLanguage language, NotificationDto notificationDto) {
        if (language.isArabic()) {
            return "إشعار من بنك هاني";
        }
        return StringUtils.hasText(notificationDto.getTitle()) ? notificationDto.getTitle() : "Hany Bank";
    }

    /**
     * A message no entry describes keeps the sender's own words. They were written in English, so
     * an Arabic reader is told what the message is and where the detail is, rather than being sent
     * an English email dressed in Arabic.
     */
    private List<String> genericBody(EmailLanguage language, NotificationDto notificationDto) {
        List<String> paragraphs = new ArrayList<>();
        String composed = notificationDto.getMessage() == null ? "" : notificationDto.getMessage();
        paragraphs.add(EmailText.lines(composed));
        if (language.isArabic()) {
            paragraphs.add("لتفاصيل أكثر، افتح تطبيق بنك هاني.");
        }
        return paragraphs;
    }

    /**
     * The code a code email carries. The publisher puts it in the message when the sender had no
     * other text to put there, so either place is the code.
     */
    private String codeOf(NotificationDto notificationDto, Map<String, String> params) {
        String fromParams = params.get(EmailMessage.CODE);
        if (StringUtils.hasText(fromParams)) {
            return fromParams.trim();
        }
        return notificationDto.getMessage() == null ? "" : notificationDto.getMessage().trim();
    }
}
