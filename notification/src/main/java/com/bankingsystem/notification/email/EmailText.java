package com.bankingsystem.notification.email;

import java.util.Map;

/** The small pieces every message in the catalogue needs: escaping, and values that read both ways. */
public final class EmailText {

    private EmailText() {
    }

    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    /**
     * A value that must keep reading left to right inside a right-to-left sentence: a code, an
     * amount, an account number, a device name. Without the isolate, an Arabic paragraph moves the
     * digits and the currency around the number and the reader sees the wrong figure.
     */
    public static String latin(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return "<span dir=\"ltr\" style=\"unicode-bidi:isolate\">" + escape(value) + "</span>";
    }

    /**
     * The same isolation as {@link #latin}, in plain text: for the subject line and the heading,
     * which carry no markup. Without it an Arabic heading reads "EGP 1250.00" instead of
     * "1250.00 EGP".
     */
    public static String isolated(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return "\u2066" + value + "\u2069";
    }

    /**
     * A value whose direction is not known when it is written: a customer's name, a place. The
     * isolate takes its direction from the first strong character in the value, so an Arabic name
     * stays Arabic and a Latin one stays Latin inside an Arabic sentence.
     */
    public static String isolatedText(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return "\u2068" + value + "\u2069";
    }

    public static String plain(String value) {
        return escape(value == null ? "" : value);
    }

    /** A composed message, with the line breaks its sender wrote kept as breaks. */
    public static String lines(String value) {
        return escape(value == null ? "" : value).replace("\n", "<br>");
    }

    /** A value from the notification, or an empty string when the sender did not supply it. */
    public static String value(Map<String, String> params, String key) {
        if (params == null || key == null) {
            return "";
        }
        String value = params.get(key);
        return value == null ? "" : value.trim();
    }

    public static boolean has(Map<String, String> params, String key) {
        return !value(params, key).isEmpty();
    }
}
