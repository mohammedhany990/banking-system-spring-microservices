package com.bankingsystem.notification.email;

import java.util.List;

import org.springframework.stereotype.Component;

/**
 * The one email the bank sends.
 *
 * <p>Every message the bank writes goes inside this shell, so a customer who gets a transfer code,
 * a password reset and a security notice sees one product rather than three. It carries the bank's
 * colours, its name in both languages, the message in the customer's language, and the code in its
 * own box when the message has one.
 *
 * <p>A right-to-left message is laid out right to left from the html element down, and every value
 * that reads left to right (a code, an amount, an account number) is isolated so it stays in one
 * piece inside the Arabic sentence.
 */
@Component
public class BankEmailTemplate {

    /** On the html element and the body: the test and anyone reading the source can see what this is. */
    public static final String MARKER = "data-hany-bank-email";

    private static final String FONT = "'Segoe UI',Tahoma,'Noto Sans Arabic','Helvetica Neue',Arial,sans-serif";
    private static final String MONO = "'Courier New',Courier,monospace";
    private static final String INK = "#17203a";
    private static final String BODY_INK = "#3c465e";
    private static final String MUTED = "#6b7488";
    private static final String BRAND = "#101b3e";
    private static final String ACCENT = "#4634b8";

    /**
     * @param title      the heading, in the message's language
     * @param paragraphs the body, already escaped
     * @param code       the code to box, or null when the message carries none
     * @param codeLabel  what the box is called
     * @param note       the small print, or empty
     */
    public String render(EmailLanguage language, String title, List<String> paragraphs, String code,
            String codeLabel, String note) {
        boolean ar = language.isArabic();
        String dir = language.direction();
        StringBuilder html = new StringBuilder(4096);

        html.append("<!doctype html>\n");
        html.append("<html lang=\"").append(language.code()).append("\" dir=\"").append(dir)
                .append("\" ").append(MARKER).append("=\"v1\">\n");
        html.append("<head>\n<meta charset=\"utf-8\">\n")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n")
                .append("<meta name=\"color-scheme\" content=\"light\">\n")
                .append("<title>").append(EmailText.escape(title)).append("</title>\n</head>\n");
        html.append("<body ").append(MARKER).append("=\"1\" data-email-language=\"").append(language.code())
                .append("\" dir=\"").append(dir)
                .append("\" style=\"margin:0;padding:0;background:#eef1f8;font-family:").append(FONT)
                .append(";color:").append(INK).append(";\">\n");

        html.append("<div style=\"display:none;max-height:0;overflow:hidden;opacity:0;color:transparent;font-size:1px;line-height:1px;\">")
                .append(EmailText.escape(title)).append("</div>\n");

        html.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" ")
                .append("style=\"background:#eef1f8;padding:28px 12px;\"><tr><td align=\"center\">\n");

        html.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" ")
                .append("style=\"max-width:600px;background:#ffffff;border:1px solid #dfe4f0;border-radius:18px;")
                .append("overflow:hidden;font-family:").append(FONT).append(";\">\n");

        html.append("<tr><td ").append(MARKER).append("-brand=\"hany-bank\" dir=\"").append(dir)
                .append("\" style=\"padding:24px 30px;background:").append(BRAND).append(";\">\n")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\"><tr>\n")
                .append("<td align=\"").append(ar ? "right" : "left")
                .append("\" style=\"color:#ffffff;font-size:19px;font-weight:700;\">")
                .append(ar ? "بنك هاني" : "Hany Bank").append("</td>\n")
                .append("<td align=\"").append(ar ? "left" : "right")
                .append("\" style=\"color:#9fb0ff;font-size:12px;font-weight:700;letter-spacing:1.6px;\">")
                .append(ar ? "Hany Bank" : "PERSONAL BANKING").append("</td>\n")
                .append("</tr></table>\n</td></tr>\n");

        html.append("<tr><td style=\"height:4px;line-height:4px;font-size:0;background:").append(ACCENT)
                .append(";\">&nbsp;</td></tr>\n");

        html.append("<tr><td style=\"padding:30px 30px 8px;\">\n")
                .append("<h1 data-email-title=\"1\" style=\"margin:0 0 18px;font-size:22px;line-height:1.5;font-weight:700;color:")
                .append(INK).append(";\">").append(EmailText.escape(title)).append("</h1>\n");
        if (paragraphs != null) {
            for (String paragraph : paragraphs) {
                html.append("<p style=\"margin:0 0 14px;font-size:16px;line-height:1.8;color:").append(BODY_INK)
                        .append(";\">").append(paragraph).append("</p>\n");
            }
        }
        html.append("</td></tr>\n");

        if (code != null && !code.isBlank()) {
            html.append("<tr><td style=\"padding:6px 30px 0;\">\n")
                    .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" ")
                    .append("style=\"background:#f2f3ff;border:1px solid #dfe2ff;border-radius:14px;\"><tr>")
                    .append("<td align=\"center\" style=\"padding:20px 12px;\">\n")
                    .append("<div style=\"font-size:11px;letter-spacing:2px;color:#5b5f8f;font-weight:700;margin-bottom:10px;\">")
                    .append(EmailText.escape(codeLabel)).append("</div>\n")
                    .append("<div data-email-code=\"1\" dir=\"ltr\" style=\"font-family:").append(MONO)
                    .append(";font-size:32px;line-height:1.25;letter-spacing:10px;font-weight:700;color:").append(ACCENT)
                    .append(";unicode-bidi:isolate;text-align:center;\">")
                    .append(EmailText.escape(code)).append("</div>\n")
                    .append("</td></tr></table>\n</td></tr>\n");
        }

        if (note != null && !note.isBlank()) {
            html.append("<tr><td style=\"padding:18px 30px 0;\"><p style=\"margin:0;font-size:14px;line-height:1.8;color:")
                    .append(MUTED).append(";\">").append(note).append("</p></td></tr>\n");
        }

        html.append("<tr><td style=\"padding:26px 30px 30px;\"></td></tr>\n");

        html.append("<tr><td data-email-footer=\"1\" style=\"padding:18px 30px;background:#f5f7fc;border-top:1px solid #e6eaf4;")
                .append("color:").append(MUTED).append(";font-size:12px;line-height:1.8;\">")
                .append(ar
                        ? "هذه رسالة آلية من بنك هاني. يُرجى عدم الرد عليها."
                        : "This is an automated message from Hany Bank. Please do not reply to it.")
                .append("</td></tr>\n");

        html.append("</table>\n</td></tr></table>\n</body>\n</html>\n");
        return html.toString();
    }
}
