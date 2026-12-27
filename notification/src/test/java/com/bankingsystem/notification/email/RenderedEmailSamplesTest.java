package com.bankingsystem.notification.email;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * Writes the two emails the bank sends for a transfer code, one in each language, into
 * {@code target/rendered-emails}. They are the same bytes the mail server would have been given,
 * kept so a person can open them in a browser and look at what a customer sees; the CI run
 * publishes them with its artifacts.
 */
class RenderedEmailSamplesTest {

    private static final String CODE = "483920";
    private static final String AMOUNT = "1250.00 EGP";

    @Test
    void writesOneArabicAndOneEnglishEmail() throws Exception {
        BankEmailTemplate template = new BankEmailTemplate();
        Map<String, String> params = Map.of(EmailMessage.CODE, CODE, EmailMessage.AMOUNT, AMOUNT);
        Path out = Path.of("target", "rendered-emails");
        Files.createDirectories(out);

        for (EmailLanguage language : EmailLanguage.values()) {
            String html = template.render(
                    language,
                    EmailMessage.TRANSFER_CODE.title(language, params),
                    EmailMessage.TRANSFER_CODE.body(language, params),
                    CODE,
                    EmailMessage.TRANSFER_CODE.codeLabel(language),
                    EmailMessage.TRANSFER_CODE.note(language, params));
            Path file = out.resolve(language.isArabic() ? "transfer-code-ar.html" : "transfer-code-en.html");
            Files.writeString(file, html, StandardCharsets.UTF_8);
            assertTrue(Files.size(file) > 1024, file + " is too small to be the whole email");
        }
    }
}
