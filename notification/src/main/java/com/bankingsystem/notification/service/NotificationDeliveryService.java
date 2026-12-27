package com.bankingsystem.notification.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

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
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setTo(notificationDto.getCustomerEmail());
            String from = StringUtils.hasText(mailFrom) ? mailFrom : mailUsername;
            if (StringUtils.hasText(from)) {
                helper.setFrom(from);
            }
            boolean codeEmail = notificationDto.getType() == com.bankingsystem.notification.entity.NotificationType.PASSWORD_RESET
                    || notificationDto.getType() == com.bankingsystem.notification.entity.NotificationType.TRANSFER_CODE;
            helper.setSubject(notificationDto.getType() == com.bankingsystem.notification.entity.NotificationType.PASSWORD_RESET
                    ? "Hany Bank password reset code"
                    : codeEmail ? "Hany Bank transfer confirmation code"
                            : "Banking System: " + notificationDto.getTitle());
            helper.setText(codeEmail
                    ? buildPasswordResetHtml(notificationDto.getMessage())
                    : buildHtml(notificationDto), true);
            mailSender.send(message);
            log.info("Sent {} email to customer {}", notificationDto.getType(), notificationDto.getCustomerId());
        } catch (MailException | MessagingException e) {
            throw new RuntimeException("Email sending failed for customer " + notificationDto.getCustomerId(), e);
        }
    }

    String buildPasswordResetHtml(String code) {
        String safeCode = escape(code);
        return "<!doctype html><html lang=\"en\"><body style=\"margin:0;padding:0;background:#f3f5fb;font-family:Arial,sans-serif;color:#17203a\">"
                + "<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" border=\"0\" style=\"background:#f3f5fb;padding:28px 12px\"><tr><td align=\"center\">"
                + "<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" border=\"0\" style=\"max-width:560px;background:#ffffff;border:1px solid #e4e8f2;border-radius:16px;overflow:hidden\">"
                + "<tr><td style=\"padding:24px 28px;background:#101b3e;color:#ffffff;font-size:20px;font-weight:700\">Hany Bank</td></tr>"
                + "<tr><td style=\"padding:28px\"><h1 style=\"margin:0 0 16px;font-size:24px;line-height:1.3;color:#17203a\">Reset your password</h1>"
                + "<p style=\"margin:0 0 20px;font-size:16px;line-height:1.6;color:#414b63\">Use this code to reset your Hany Bank password. It expires in 10 minutes and can be used once.</p>"
                + "<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" border=\"0\"><tr><td align=\"center\" style=\"padding:18px 12px;background:#f2f3ff;border:1px solid #e0e2ff;border-radius:12px;font-size:32px;line-height:1.3;letter-spacing:6px;font-weight:700;color:#4634b8\"><span id=\"otp-code\">"
                + safeCode + "</span></td></tr></table>"
                + "<p style=\"margin:20px 0 0;font-size:14px;line-height:1.6;color:#59637a\">If you did not ask to reset your password, ignore this email. Your password will not change.</p></td></tr>"
                + "<tr><td style=\"padding:16px 28px;background:#f8f9fc;color:#737d92;font-size:12px;line-height:1.5\">This is an automated message from Hany Bank.</td></tr>"
                + "</table></td></tr></table></body></html>";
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
