package com.bankingsystem.user.service;

import java.util.HashMap;
import java.util.Map;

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
 * <p>Each notice names the bank's message it is, and passes the few facts that message needs, so
 * the email reads the same way for every customer and in both of the bank's languages.
 *
 * <p>A notification that cannot be sent never fails the change that caused it; the change already
 * happened and the audit log still records it.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SecurityNotice {

    private static final String SECURITY = "SECURITY";

    /** The names the notification service's message catalogue knows these notices by. */
    static final String PASSWORD_CHANGED = "PASSWORD_CHANGED";
    static final String PASSWORD_RESET_DONE = "PASSWORD_RESET_DONE";
    static final String TWO_FACTOR_ON = "TWO_FACTOR_ON";
    static final String TWO_FACTOR_OFF = "TWO_FACTOR_OFF";
    static final String NEW_DEVICE = "NEW_DEVICE";
    static final String SESSION_ENDED = "SESSION_ENDED";
    static final String OTHER_SESSIONS_ENDED = "OTHER_SESSIONS_ENDED";

    private static final String DEVICE = "device";
    private static final String LOCATION = "location";
    private static final String COUNT = "count";

    private final NotificationClient notificationClient;

    public void passwordChanged(User user) {
        send(user, PASSWORD_CHANGED, "Your password was changed",
                "The password on your Hany Bank account was changed. Every other device was signed out. "
                        + "If this was not you, reset your password now and contact the bank.",
                Map.of());
    }

    public void passwordReset(User user) {
        send(user, PASSWORD_RESET_DONE, "Your password was reset",
                "Your Hany Bank password was reset with a code sent to your email. Every other device was signed out. "
                        + "If this was not you, contact the bank immediately.",
                Map.of());
    }

    public void twoFactorChanged(User user, boolean enabled) {
        send(user,
                enabled ? TWO_FACTOR_ON : TWO_FACTOR_OFF,
                enabled ? "Two-factor authentication is on" : "Two-factor authentication is off",
                enabled
                        ? "Two-factor authentication was switched on for your Hany Bank account. Signing in now needs a code from your authenticator app."
                        : "Two-factor authentication was switched off for your Hany Bank account. Signing in now needs only your password. If this was not you, switch it back on and change your password.",
                Map.of());
    }

    public void sessionEnded(User user, String deviceLabel) {
        Map<String, String> params = new HashMap<>();
        params.put(DEVICE, deviceLabel);
        send(user, SESSION_ENDED, "A device was signed out",
                "You signed out " + deviceLabel + " from your Hany Bank account. That device has to sign in again.",
                params);
    }

    public void newDevice(User user, String deviceLabel, String location) {
        String where = location == null ? "" : " (roughly " + location + ")";
        Map<String, String> params = new HashMap<>();
        params.put(DEVICE, deviceLabel);
        if (location != null) {
            params.put(LOCATION, location);
        }
        send(user, NEW_DEVICE, "New device signed in",
                "Your Hany Bank account was signed in from " + deviceLabel + where
                        + ". If this was not you, change your password now: it signs every other device out.",
                params);
    }

    public void otherSessionsEnded(User user, int count) {
        Map<String, String> params = new HashMap<>();
        params.put(COUNT, String.valueOf(count));
        send(user, OTHER_SESSIONS_ENDED, "Other devices were signed out",
                count + (count == 1 ? " other device was" : " other devices were")
                        + " signed out of your Hany Bank account. If you did not do this, change your password now.",
                params);
    }

    private void send(User user, String template, String title, String message, Map<String, String> params) {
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
                    .template(template)
                    .params(params)
                    .build());
        } catch (Exception e) {
            log.warn("Security notice '{}' could not be delivered for user {}", title, user.getUsername(), e);
        }
    }
}
