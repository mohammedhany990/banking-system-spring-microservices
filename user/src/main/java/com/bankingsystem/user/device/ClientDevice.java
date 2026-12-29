package com.bankingsystem.user.device;

import jakarta.servlet.http.HttpServletRequest;

/**
 * What the service can honestly say about where a sign-in came from: the browser or client that
 * announced itself, the address the request arrived on, and the time zone the browser reports.
 * Nothing here is guessed beyond the user agent string, and an empty user agent stays unknown
 * rather than being labelled with something that looks precise.
 */
public record ClientDevice(String label, String timeZone, String ipAddress) {

    private static final String UNKNOWN_LABEL = "Unknown device";
    private static final String UNKNOWN_CODE = "unknown";

    public static ClientDevice from(HttpServletRequest request, String reportedTimeZone) {
        return new ClientDevice(
                labelFor(request.getHeader("User-Agent")),
                blankToNull(reportedTimeZone),
                addressOf(request));
    }

    /**
     * The same device for a sentence the console renders in the reader's language: an unnamed device
     * is a code the dictionary knows, and a named one is a product name that reads the same in both.
     */
    public String auditCode() {
        return UNKNOWN_LABEL.equals(label) ? UNKNOWN_CODE : label;
    }

    /**
     * The city part of the reported time zone ("Africa/Cairo" answers "Cairo"), which is as close
     * to a location as an honest service gets without a geo-IP database behind it.
     */
    public String roughLocation() {
        if (timeZone == null || !timeZone.contains("/")) {
            return null;
        }
        String city = timeZone.substring(timeZone.lastIndexOf('/') + 1).replace('_', ' ');
        return city.isBlank() ? null : city;
    }

    static String labelFor(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return UNKNOWN_LABEL;
        }
        String browser = browserName(userAgent);
        String platform = platformName(userAgent);
        if (browser == null && platform == null) {
            return UNKNOWN_LABEL;
        }
        if (browser == null) {
            return platform;
        }
        if (platform == null) {
            return browser;
        }
        return browser + " on " + platform;
    }

    private static String browserName(String userAgent) {
        if (userAgent.contains("Edg/")) {
            return "Edge";
        }
        if (userAgent.contains("OPR/") || userAgent.contains("Opera")) {
            return "Opera";
        }
        if (userAgent.contains("Chrome/") || userAgent.contains("CriOS")) {
            return "Chrome";
        }
        if (userAgent.contains("Firefox/") || userAgent.contains("FxiOS")) {
            return "Firefox";
        }
        if (userAgent.contains("Safari/")) {
            return "Safari";
        }
        if (userAgent.contains("okhttp")) {
            return "Mobile app";
        }
        if (userAgent.contains("curl/")) {
            return "Command line";
        }
        if (userAgent.contains("PostmanRuntime")) {
            return "Postman";
        }
        return null;
    }

    private static String platformName(String userAgent) {
        if (userAgent.contains("Android")) {
            return "Android";
        }
        if (userAgent.contains("iPhone") || userAgent.contains("iPad") || userAgent.contains("iOS")) {
            return "iOS";
        }
        if (userAgent.contains("Windows")) {
            return "Windows";
        }
        if (userAgent.contains("Macintosh") || userAgent.contains("Mac OS X")) {
            return "macOS";
        }
        if (userAgent.contains("Linux")) {
            return "Linux";
        }
        return null;
    }

    private static String addressOf(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
