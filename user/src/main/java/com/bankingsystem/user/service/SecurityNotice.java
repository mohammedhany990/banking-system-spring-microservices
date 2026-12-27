package com.bankingsystem.user.service;

import org.springframework.stereotype.Service;

import com.bankingsystem.user.client.NotificationClient;
import com.bankingsystem.user.dto.SecurityNotificationRequest;
import com.bankingsystem.user.entity.User;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The message a customer gets when something about their security changes. It goes to the
 * in-app inbox and, when the mail settings are on, to their email: the point is that a change
 * they did not make reaches them without them opening the app.
 *
 * A notification that cannot be sent never fails the change that caused it; the change already
 * happened and the audit log still records it.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SecurityNotice {

    private static final String SECURITY = "SECURITY";

    private final NotificationClient notificationClient;

    public void passwordChanged(User user) {
        send(user, "Your password was changed",
                "The password on your Hany Bank account was changed. Every other device was signed out. "
                        + "If this was not you, reset your password now and contact the bank.");
    }

    public void passwordReset(User user) {
        send(user, "Your password was reset",
                "Your Hany Bank password was reset with a code sent to your email. Every other device was signed out. "
                        + "If this was not you, contact the bank immediately.");
    }

    public void twoFactorChanged(User user, boolean enabled) {
        send(user, enabled ? "Two-factor authentication is on" : "Two-factor authentication is off",
                enabled
                        ? "Two-factor authentication was switched on for your Hany Bank account. Signing in now needs a code from your authenticator app."
                        : "Two-factor authentication was switched off for your Hany Bank account. Signing in now needs only your password. If this was not you, switch it back on and change your password.");
    }

    public void sessionEnded(User user, String deviceLabel) {
        send(user, "A device was signed out",
                "You signed out " + deviceLabel + " from your Hany Bank account. That device has to sign in again.");
    }

    public void newDevice(User user, String deviceLabel, String location) {
        String where = location == null ? "" : " (roughly " + location + ")";
        send(user, "New device signed in",
                "Your Hany Bank account was signed in from " + deviceLabel + where
                        + ". If this was not you, change your password now: it signs every other device out.");
    }

    public void otherSessionsEnded(User user, int count) {
        send(user, "Other devices were signed out",
                count + (count == 1 ? " other device was" : " other devices were")
                        + " signed out of your Hany Bank account. If you did not do this, change your password now.");
    }

    private void send(User user, String title, String message) {
        if (user == null || user.getCustomerId() == null || user.getEmail() == null) {
            return;
        }
        try {
            notificationClient.createNotification(SecurityNotificationRequest.builder()
                    .customerId(user.getCustomerId())
                    .customerEmail(user.getEmail())
                    .title(title)
                    .message(message)
                    .type(SECURITY)
                    .build());
        } catch (Exception e) {
            log.warn("Security notice '{}' could not be delivered for user {}", title, user.getUsername(), e);
        }
    }
}
