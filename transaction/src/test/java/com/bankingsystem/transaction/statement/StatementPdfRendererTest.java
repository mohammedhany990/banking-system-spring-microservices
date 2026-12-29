package com.bankingsystem.transaction.statement;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.bankingsystem.transaction.dto.StatementLine;

/**
 * Prints real statements and reads them back. A PDF is only proven by opening it: the assertions
 * below check the page count, the figures a customer checks, and, for Arabic, that the text a
 * reader extracts is the Arabic that was typed rather than disconnected letters or a reversed
 * line. The two files are left in target/statement-pdfs so they can be looked at.
 */
class StatementPdfRendererTest {

    private static final Path OUTPUT = Path.of("target", "statement-pdfs");

    @Test
    @DisplayName("the English statement carries the bank, the customer, the balances and every row")
    void englishStatementCarriesItsFigures() throws Exception {
        byte[] pdf = new StatementPdfRenderer(StatementLanguage.EN).render(sample(StatementLanguage.EN));
        Path file = keep("statement-en.pdf", pdf);

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
        }

        String text = textOf(pdf);
        assertThat(text).contains("Hany Bank", "Account statement", "Mohammed Hany", "****4417");
        assertThat(text).contains("Opening balance", "Closing balance", "12,500.00", "9,320.50");
        assertThat(text).contains("TXN-4F2A9C1B8E0D", "15,679.50", "-15,679.50", "+12,500.00");
        assertThat(text).contains("Salary for December", "Transfer to savings", "Signed amount (+/-)");
        assertThat(text).contains("Page 1 of 1");
        assertThat(Files.size(file)).isGreaterThan(1_000L);
    }

    @Test
    @DisplayName("the Arabic statement extracts as shaped, correctly ordered Arabic")
    void arabicStatementIsReadable() throws Exception {
        byte[] pdf = new StatementPdfRenderer(StatementLanguage.AR).render(sample(StatementLanguage.AR));
        Path file = keep("statement-ar.pdf", pdf);

        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
        }

        String text = textOf(pdf);
        assertThat(text).contains("بنك هاني", "كشف حساب", "محمد هاني");
        assertThat(text).contains("رصيد بداية الفترة", "رصيد نهاية الفترة", "المرجع", "الحالة");
        assertThat(text).contains("راتب ديسمبر", "تحويل إلى حساب التوفير", "بالإشارة");
        assertThat(text).contains("12,500.00", "9,320.50", "TXN-4F2A9C1B8E0D");
        // A debit is read as a minus in front of the number, not as a dash after it.
        assertThat(text).contains("-15,679.50").contains("+12,500.00");
        assertThat(text).contains("صفحة 1 من 1");

        assertThat(text).doesNotContain("?").doesNotContain("\uFFFD");
        assertThat(text).doesNotContain(reversed("كشف حساب"));
        assertThat(Files.size(file)).isGreaterThan(1_000L);
    }

    @Test
    @DisplayName("a statement longer than a page numbers every page and says how many there are")
    void longStatementNumbersItsPages() throws Exception {
        List<StatementLine> rows = new ArrayList<>();
        BigDecimal balance = new BigDecimal("1000.00");
        for (int i = 0; i < 90; i++) {
            BigDecimal amount = new BigDecimal("25.00");
            balance = balance.add(amount);
            rows.add(line(LocalDateTime.of(2026, 12, 1, 8, 0).plusHours(i), "TXN-" + String.format("%012d", i),
                    "DEPOSIT", "COMPLETED", "IN", "Salary", amount.toPlainString(), amount.toPlainString(),
                    balance.toPlainString()));
        }
        StatementPdfData data = new StatementPdfData("Mohammed Hany", "****4417",
                LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2026, 12, 28, 23, 59, 59),
                new BigDecimal("1000.00"), balance, rows.size(), rows,
                LocalDateTime.of(2026, 12, 28, 1, 20), StatementLanguage.EN);

        byte[] pdf = new StatementPdfRenderer(StatementLanguage.EN).render(data);
        keep("statement-long.pdf", pdf);
        int pages;
        try (PDDocument document = Loader.loadPDF(pdf)) {
            pages = document.getNumberOfPages();
        }
        assertThat(pages).isGreaterThan(1);

        String text = textOf(pdf);
        assertThat(text).contains("Page 1 of " + pages).contains("Page " + pages + " of " + pages);
    }

    private static StatementPdfData sample(StatementLanguage language) {
        boolean arabic = language == StatementLanguage.AR;
        String name = arabic ? "محمد هاني" : "Mohammed Hany";
        List<StatementLine> described = List.of(
                line(LocalDateTime.of(2026, 12, 3, 9, 15), "TXN-4F2A9C1B8E0D", "DEPOSIT", "COMPLETED", "IN",
                        arabic ? "راتب ديسمبر" : "Salary for December", "12500.00", "12500.00", "25000.00"),
                line(LocalDateTime.of(2026, 12, 11, 14, 42), "TXN-9B7C3D5E1A20", "TRANSFER", "COMPLETED", "OUT",
                        arabic ? "تحويل إلى حساب التوفير" : "Transfer to savings", "15679.50", "-15679.50", "9320.50"));
        return new StatementPdfData(name, "****4417",
                LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2026, 12, 28, 23, 59, 59),
                new BigDecimal("12500.00"), new BigDecimal("9320.50"), described.size(), described,
                LocalDateTime.of(2026, 12, 28, 1, 20), language);
    }

    private static StatementLine line(LocalDateTime date, String reference, String type, String status,
            String direction, String description, String amount, String signedAmount, String balance) {
        return StatementLine.builder()
                .date(date)
                .reference(reference)
                .type(type)
                .status(status)
                .direction(direction)
                .description(description)
                .amount(new BigDecimal(amount))
                .signedAmount(new BigDecimal(signedAmount))
                .balance(new BigDecimal(balance))
                .build();
    }

    private static String textOf(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String text = Normalizer.normalize(stripper.getText(document), Normalizer.Form.NFKC);
            return text.replaceAll("[\\t ]+", " ");
        }
    }

    private static Path keep(String name, byte[] pdf) throws IOException {
        Files.createDirectories(OUTPUT);
        Path file = OUTPUT.resolve(name);
        Files.write(file, pdf);
        return file;
    }

    private static String reversed(String value) {
        return new StringBuilder(value).reverse().toString();
    }
}
