package com.bankingsystem.notification.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import com.bankingsystem.notification.dto.NotificationDto;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class NotificationDeliveryService {

    private final JavaMailSender mailSender;

    @Value("${notification.email-enabled:false}")
    private boolean emailEnabled;

    public void sendNotification(NotificationDto notificationDto) {
        if (!emailEnabled) {
            log.info("Email delivery disabled; stored in-app notification {} for customer {}",
                    notificationDto.getType(), notificationDto.getCustomerId());
            return;
        }
        sendEmail(notificationDto);
    }

    private void sendEmail(NotificationDto notificationDto) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setTo(notificationDto.getCustomerEmail());
            helper.setSubject("Banking System: " + notificationDto.getTitle());
            helper.setText(buildHtml(notificationDto), true);
            mailSender.send(message);
            log.info("Sent {} email to customer {}", notificationDto.getType(), notificationDto.getCustomerId());
        } catch (MailException | MessagingException e) {
            throw new RuntimeException("Email sending failed for customer " + notificationDto.getCustomerId(), e);
        }
    }

    private String buildHtml(NotificationDto dto) {
        String safeTitle = escape(dto.getTitle());
        String safeBody = escape(dto.getMessage()).replace("\n", "<br>");
        return "<div style=\"font-family:Arial,sans-serif;max-width:560px;margin:auto;border:1px solid #e5e7eb;border-radius:12px;overflow:hidden\">"
                + "<div style=\"background:#0f3d5c;padding:20px 24px;color:#fff;font-size:18px;font-weight:bold\">Banking System</div>"
                + "<div style=\"padding:24px\">"
                + "<h2 style=\"margin:0 0 12px;color:#0f3d5c\">" + safeTitle + "</h2>"
                + "<p style=\"color:#374151;line-height:1.6\">" + safeBody + "</p>"
                + "</div>"
                + "<div style=\"padding:12px 24px;background:#f9fafb;color:#9ca3af;font-size:12px\">This is an automated message from Banking System.</div>"
                + "</div>";
    }

    private String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
