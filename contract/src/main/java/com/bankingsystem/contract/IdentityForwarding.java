package com.bankingsystem.contract;

public final class IdentityForwarding {

    public static final String SERVICE_ROLE = "SERVICE";

    private static final String NOTIFICATION_SERVICE = "notification-service";

    private IdentityForwarding() {
    }

    public static boolean forwardsPersonToken(String targetService, String callerRole) {
        if (NOTIFICATION_SERVICE.equals(targetService)) {
            return false;
        }
        return !SERVICE_ROLE.equals(callerRole);
    }
}
