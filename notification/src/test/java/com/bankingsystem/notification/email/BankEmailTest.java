package com.bankingsystem.notification.email;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * The one email, message by message and language by language.
 *
 * <p>Two things are being proved here. Every message the bank sends arrives inside the same shell,
 * so a customer cannot tell which service wrote it, and a message that carries a code shows that
 * code in the box the shell provides. And a customer who reads the bank in Arabic gets an Arabic
 * message laid out right to left, not the English one with the direction flipped: the Arabic body
 * is written, not fallen back to.
 */
class BankEmailTest {

    private static final Pattern ARABIC = Pattern.compile("\\p{InArabic}");
    private static final String CODE = "483920";
    private static final String AMOUNT = "1250.00 EGP";

    private final BankEmailTemplate template = new BankEmailTemplate();

    private Map<String, String> params() {
        Map<String, String> params = new HashMap<>();
        params.put(EmailMessage.CODE, CODE);
        params.put(EmailMessage.AMOUNT, AMOUNT);
        params.put(EmailMessage.NAME, "Mohammed");
        params.put(EmailMessage.ACCOUNT_NUMBER, "1000234567");
        params.put(EmailMessage.BALANCE, "0.00 EGP");
        params.put(EmailMessage.DEVICE, "iPhone 15 · Safari");
        params.put(EmailMessage.LOCATION, "Cairo, EG");
        params.put(EmailMessage.COUNT, "3");
        return params;
    }

    private String render(EmailMessage message, EmailLanguage language) {
        Map<String, String> params = params();
        String title = message == EmailMessage.GENERIC
                ? (language.isArabic() ? "إشعار من بنك هاني" : "Your statement is ready")
                : message.title(language, params);
        return template.render(language, title, message.body(language, params),
                message.carriesCode() ? CODE : null, message.codeLabel(language), message.note(language, params));
    }

    @Test
    void everyMessageIsTheSameShellWithTheBanksNameOnIt() {
        for (EmailMessage message : EmailMessage.values()) {
            for (EmailLanguage language : EmailLanguage.values()) {
                String html = render(message, language);
                String where = message + " in " + language;
                assertTrue(html.contains(BankEmailTemplate.MARKER + "=\"1\""), where + ": no marker on the body");
                assertTrue(html.contains(BankEmailTemplate.MARKER + "-brand=\"hany-bank\""), where + ": no brand");
                assertTrue(html.contains("data-email-title=\"1\""), where + ": no title");
                assertTrue(html.contains("data-email-footer=\"1\""), where + ": no footer");
                assertTrue(html.contains("lang=\"" + language.code() + "\""), where + ": wrong language");
                assertTrue(html.contains("dir=\"" + language.direction() + "\""), where + ": wrong direction");
                assertTrue(html.contains("Hany Bank"), where + ": the bank is not named");
                if (language.isArabic()) {
                    assertTrue(html.contains("بنك هاني"), where + ": the bank is not named in Arabic");
                } else {
                    assertFalse(ARABIC.matcher(html).find(), where + ": an English email with Arabic in it");
                }
            }
        }
    }

    @Test
    void aCodeMessagePutsItsCodeInTheBox() {
        for (EmailMessage message : EmailMessage.values()) {
            String html = render(message, EmailLanguage.EN);
            if (message.carriesCode()) {
                assertTrue(html.contains("data-email-code=\"1\""), message + ": no code box");
                assertTrue(html.contains(CODE), message + ": the code is not in the box");
            } else {
                assertFalse(html.contains("data-email-code"), message + ": a code box on a message with no code");
            }
        }
    }

    @Test
    void theTransferCodeCarriesTheAmountTheTransferIsFor() {
        String html = render(EmailMessage.TRANSFER_CODE, EmailLanguage.EN);
        assertTrue(html.contains(AMOUNT), "the amount is missing from the transfer email");
        assertTrue(html.contains(CODE));
    }

    @Test
    void theArabicEmailIsWrittenInArabicAndLaidOutRightToLeft() {
        for (EmailMessage message : EmailMessage.values()) {
            if (message == EmailMessage.GENERIC) {
                continue;
            }
            String html = render(message, EmailLanguage.AR);
            assertTrue(ARABIC.matcher(html).find(), message + ": the Arabic email has no Arabic in it");
            assertTrue(html.contains("dir=\"rtl\""), message + ": the Arabic email is not right to left");
            assertFalse(html.contains(englishBodyOpening(message)),
                    message + ": the Arabic email fell back to the English message");
        }
    }

    @Test
    void theArabicCodeAndAmountKeepReadingLeftToRight() {
        String html = render(EmailMessage.TRANSFER_CODE, EmailLanguage.AR);
        assertTrue(html.contains("unicode-bidi:isolate"), "nothing is isolated inside the Arabic message");
        assertTrue(html.contains("dir=\"ltr\""), "the code box does not read left to right");
        assertTrue(html.contains(">" + AMOUNT + "</span>"), "the amount is not isolated as one left-to-right run");
        assertTrue(html.contains(">" + CODE + "</div>"), "the code is not in its box");
    }

    @Test
    void theArabicHeadingKeepsTheAmountReadingLeftToRight() {
        String title = EmailMessage.TRANSFER_CODE.title(EmailLanguage.AR, params());
        assertTrue(title.contains("\u2066" + AMOUNT + "\u2069"),
                "the amount in the Arabic heading is not isolated, so it reads back to front");
        assertTrue(title.contains("تأكيد تحويل"));
    }

    @Test
    void theArabicTitlesAreArabicAndTheEnglishOnesAreNot() {
        for (EmailMessage message : EmailMessage.values()) {
            if (message == EmailMessage.GENERIC) {
                continue;
            }
            assertTrue(ARABIC.matcher(message.title(EmailLanguage.AR, params())).find(),
                    message + ": no Arabic title");
            assertFalse(ARABIC.matcher(message.title(EmailLanguage.EN, params())).find(),
                    message + ": the English title has Arabic in it");
        }
    }

    @Test
    void aMessageTheCatalogueDoesNotKnowStillGetsTheShell() {
        String html = template.render(EmailLanguage.EN, "Your statement is ready",
                java.util.List.of("Open the app to read it"), null, "", "");
        assertTrue(html.contains(BankEmailTemplate.MARKER + "=\"1\""));
        assertTrue(html.contains("Your statement is ready"));
        assertFalse(html.contains("data-email-code"));
    }

    /** The opening words of this message's English body, which an Arabic email must not contain. */
    private String englishBodyOpening(EmailMessage message) {
        String english = message.body(EmailLanguage.EN, params()).get(0);
        return english.length() <= 28 ? english : english.substring(0, 28);
    }
}
