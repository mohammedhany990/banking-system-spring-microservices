package com.bankingsystem.transaction.statement;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import com.bankingsystem.transaction.dto.StatementLine;
import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;

/**
 * The statement as a real PDF: the bank's name, the customer, the masked account, the period, the
 * balances, and every row with its date, direction, type, status, reference, amount, signed amount
 * and running balance, closed by a footer that says when it was produced and which page it is.
 *
 * The Arabic is the part that needs care, and {@link ArabicText} does it: shaping and bidi
 * ordering happen before the text reaches the PDF, so Arabic prints joined and right to left
 * while Latin references and numbers keep their own order inside the line.
 */
public final class StatementPdfRenderer {

    private static final float MARGIN = 36f;
    private static final float HEADER_ROOM = 112f;
    private static final float FOOTER_ROOM = 62f;
    private static final float[] COLUMNS = {54f, 50f, 74f, 48f, 78f, 64f, 84f, 70f};
    private static final float[] SUMMARY_COLUMNS = {0.40f, 1.57f, 0.70f, 1.33f};

    private static final Color INK = new Color(30, 33, 58);
    private static final Color MUTED = new Color(94, 99, 122);
    private static final Color BRAND = new Color(59, 63, 143);
    private static final Color RULE = new Color(214, 216, 232);
    private static final Color ZEBRA = new Color(245, 246, 251);
    private static final Color INCOMING = new Color(21, 115, 71);
    private static final Color OUTGOING = new Color(168, 38, 52);

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final StatementLanguage language;
    private final StatementLabels labels;
    private final StatementTypeface typeface;
    private final NumberFormat numbers;

    public StatementPdfRenderer(StatementLanguage language) {
        this.language = language;
        this.labels = StatementLabels.of(language);
        this.typeface = new StatementTypeface();
        this.numbers = NumberFormat.getNumberInstance(Locale.US);
        this.numbers.setMinimumFractionDigits(2);
        this.numbers.setMaximumFractionDigits(2);
    }

    public byte[] render(StatementPdfData data) {
        Pages counting = new Pages();
        build(data, counting, 0);
        return build(data, new Pages(), counting.total);
    }

    private byte[] build(StatementPdfData data, Pages pages, int totalPages) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(64 * 1024);
        Document document = new Document(PageSize.A4, MARGIN, MARGIN, HEADER_ROOM, FOOTER_ROOM);
        try {
            PdfWriter writer = PdfWriter.getInstance(document, out);
            writer.setPageEvent(new Chrome(pages, totalPages, data));
            document.open();
            document.add(summary(data));
            document.add(rowTable(data));
            addTruncationNote(document, data);
        } catch (DocumentException e) {
            throw new IllegalStateException("The statement could not be laid out", e);
        } finally {
            document.close();
        }
        return out.toByteArray();
    }

    private PdfPTable summary(StatementPdfData data) {
        PdfPTable table = new PdfPTable(4);
        table.setWidths(language.isArabic() ? mirrored(SUMMARY_COLUMNS) : SUMMARY_COLUMNS);
        table.setWidthPercentage(100f);
        table.setSpacingAfter(16f);
        table.getDefaultCell().setBorder(Rectangle.NO_BORDER);

        infoRow(table, labels.customer, nullToEmpty(data.customerName()),
                labels.openingBalance, money(data.openingBalance()));
        infoRow(table, labels.account, nullToEmpty(data.accountNumber()),
                labels.closingBalance, money(data.closingBalance()));
        infoRow(table, labels.period, period(data), labels.transactions, String.valueOf(data.totalRows()));
        return table;
    }

    private void infoRow(PdfPTable table, String firstLabel, String firstValue,
            String secondLabel, String secondValue) {
        List<PdfPCell> cells = new ArrayList<>(4);
        cells.add(infoLabel(firstLabel));
        cells.add(infoValue(firstValue));
        cells.add(infoLabel(secondLabel));
        cells.add(infoValue(secondValue));
        if (language.isArabic()) {
            Collections.reverse(cells);
        }
        cells.forEach(table::addCell);
    }

    private PdfPCell infoLabel(String text) {
        PdfPCell cell = new PdfPCell(typeface.phrase(text, 8.5f, MUTED));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPaddingTop(2.5f);
        cell.setPaddingBottom(2.5f);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setHorizontalAlignment(language.isArabic() ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
        return cell;
    }

    private PdfPCell infoValue(String text) {
        PdfPCell cell = new PdfPCell(typeface.phrase(text, 9.5f, INK));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPaddingTop(2.5f);
        cell.setPaddingBottom(2.5f);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setHorizontalAlignment(language.isArabic() ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
        return cell;
    }

    private PdfPTable rowTable(StatementPdfData data) {
        PdfPTable table = new PdfPTable(COLUMNS.length);
        table.setWidths(COLUMNS);
        table.setWidthPercentage(100f);
        table.setHeaderRows(1);
        table.setSplitLate(false);

        String[] headings = {labels.date, labels.direction, labels.type, labels.status,
            labels.reference, labels.amount, labels.signedAmount, labels.runningBalance};
        for (int column = 0; column < headings.length; column++) {
            table.addCell(headingCell(headings[column], numeric(column)));
        }

        List<StatementLine> rows = data.rows() == null ? List.of() : data.rows();
        int index = 0;
        for (StatementLine line : rows) {
            boolean shaded = index++ % 2 == 1;
            table.addCell(cell(datePhrase(line), false, shaded));
            table.addCell(cell(typeface.phrase(labels.direction(line.getDirection()), 7.5f,
                    "IN".equals(line.getDirection()) ? INCOMING : OUTGOING), false, shaded));
            table.addCell(cell(typePhrase(line), false, shaded));
            table.addCell(cell(typeface.phrase(labels.status(line.getStatus()), 7.5f, INK), false, shaded));
            table.addCell(cell(typeface.phrase(nullToEmpty(line.getReference()), 7f, MUTED), false, shaded));
            table.addCell(cell(typeface.phrase(money(line.getAmount()), 7.5f, INK), true, shaded));
            table.addCell(cell(typeface.phrase(signed(line.getSignedAmount()), 7.5f,
                    isNegative(line.getSignedAmount()) ? OUTGOING : INCOMING), true, shaded));
            table.addCell(cell(typeface.phrase(money(line.getBalance()), 7.5f, INK), true, shaded));
        }

        if (rows.isEmpty()) {
            PdfPCell empty = new PdfPCell(typeface.phrase(labels.empty, 9f, MUTED));
            empty.setColspan(COLUMNS.length);
            empty.setBorder(Rectangle.NO_BORDER);
            empty.setPaddingTop(14f);
            empty.setPaddingBottom(14f);
            empty.setHorizontalAlignment(language.isArabic() ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
            table.addCell(empty);
        }
        return table;
    }

    private void addTruncationNote(Document document, StatementPdfData data) throws DocumentException {
        int shown = data.rows() == null ? 0 : data.rows().size();
        if (data.totalRows() <= shown) {
            return;
        }
        String note = labels.truncated
                .replace("{total}", String.valueOf(data.totalRows()))
                .replace("{shown}", String.valueOf(shown));
        Paragraph paragraph = new Paragraph(typeface.phrase(note, 8f, MUTED));
        paragraph.setSpacingBefore(10f);
        paragraph.setAlignment(language.isArabic() ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
        document.add(paragraph);
    }

    private PdfPCell headingCell(String text, boolean numeric) {
        PdfPCell cell = new PdfPCell(typeface.phrase(text, 7.5f, Color.WHITE));
        cell.setBackgroundColor(BRAND);
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPaddingTop(5f);
        cell.setPaddingBottom(5f);
        cell.setPaddingLeft(4f);
        cell.setPaddingRight(4f);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setHorizontalAlignment(alignment(numeric));
        return cell;
    }

    private PdfPCell cell(Phrase phrase, boolean numeric, boolean shaded) {
        PdfPCell cell = new PdfPCell(phrase);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(RULE);
        cell.setBorderWidth(0.5f);
        cell.setPaddingTop(4f);
        cell.setPaddingBottom(4f);
        cell.setPaddingLeft(4f);
        cell.setPaddingRight(4f);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setHorizontalAlignment(alignment(numeric));
        if (shaded) {
            cell.setBackgroundColor(ZEBRA);
        }
        return cell;
    }

    private int alignment(boolean numeric) {
        return numeric || language.isArabic() ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT;
    }

    /**
     * The type, and under it what the row was for. A statement that only says "Transfer" cannot
     * answer what the money left for, which is the question a customer opens a statement with.
     */
    private Phrase typePhrase(StatementLine line) {
        Phrase phrase = typeface.phrase(labels.type(line.getType()), 7.5f, INK);
        String narrated = StatementLabels.narration(language, line.getDescriptionCode(),
                line.getDescriptionParam(), line.getDescriptionParam2());
        String description = narrated != null ? narrated : nullToEmpty(line.getDescription()).trim();
        if (!description.isEmpty()) {
            phrase.add(Chunk.NEWLINE);
            phrase.add(typeface.phrase(shorten(description, 56), 6.8f, MUTED));
        }
        String source = StatementLabels.source(language, line.getSource());
        String reference = nullToEmpty(line.getSourceReference()).trim();
        if (!source.isEmpty() || !reference.isEmpty()) {
            phrase.add(Chunk.NEWLINE);
            phrase.add(typeface.phrase(shorten(source + (reference.isEmpty() ? "" : " · " + reference), 56),
                    6.8f, MUTED));
        }
        return phrase;
    }

    private static String shorten(String value, int limit) {
        return value.length() <= limit ? value : value.substring(0, limit - 1) + "…";
    }

    private Phrase datePhrase(StatementLine line) {
        if (line.getDate() == null) {
            return typeface.phrase("", 7.5f, INK);
        }
        Phrase phrase = typeface.phrase(DAY.format(line.getDate()), 7.5f, INK);
        phrase.add(Chunk.NEWLINE);
        phrase.add(typeface.phrase(CLOCK.format(line.getDate()), 7f, MUTED));
        return phrase;
    }

    private boolean numeric(int column) {
        return column >= 5;
    }

    private String period(StatementPdfData data) {
        if (data.from() == null || data.from().getYear() <= 1970) {
            return labels.allTime;
        }
        String from = DAY.format(data.from());
        return data.to() == null ? from : from + " - " + DAY.format(data.to());
    }

    private String money(BigDecimal value) {
        BigDecimal amount = value == null ? BigDecimal.ZERO : value;
        return numbers.format(amount) + " " + labels.currency;
    }

    private String signed(BigDecimal value) {
        BigDecimal amount = value == null ? BigDecimal.ZERO : value;
        // The sign belongs to the number, not to the line: in a right-to-left run a minus resolves as a
        // separator and ends up after the digits, so a debit printed as "15,679.50-" and read as a
        // trailing dash. The sign and the digits are one left-to-right run inside the line, and the
        // currency stays outside it, in the line's own direction, where the amount column puts it too.
        // The left-to-right mark inside the isolate is what keeps the sign in front: a minus at the start
        // of a run is a separator with nothing to attach to, so without it the line is free to move it.
        return "\u2066\u200e" + (amount.signum() < 0 ? "-" : "+") + numbers.format(amount.abs()) + "\u2069"
                + " " + labels.currency;
    }

    /** The same widths read from the other edge, so the labels sit against the margin they start from. */
    private static float[] mirrored(float[] widths) {
        float[] mirrored = new float[widths.length];
        for (int i = 0; i < widths.length; i++) {
            mirrored[i] = widths[widths.length - 1 - i];
        }
        return mirrored;
    }

    private static boolean isNegative(BigDecimal value) {
        return value != null && value.signum() < 0;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private void text(PdfContentByte canvas, String logical, float size, Color color, int alignment,
            float x, float y) {
        ColumnText.showTextAligned(canvas, alignment, typeface.phrase(logical, size, color), x, y, 0f);
    }

    private void drawHeader(PdfWriter writer, StatementPdfData data) {
        PdfContentByte canvas = writer.getDirectContent();
        float width = PageSize.A4.getWidth();
        float left = MARGIN;
        float right = width - MARGIN;
        float top = PageSize.A4.getHeight() - 48f;
        boolean arabic = language.isArabic();

        text(canvas, labels.bankName, 18f, INK, arabic ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT,
                arabic ? right : left, top);
        text(canvas, labels.documentTitle, 10f, MUTED, arabic ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT,
                arabic ? right : left, top - 19f);
        text(canvas, nullToEmpty(data.accountNumber()), 10f, INK,
                arabic ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT, arabic ? left : right, top - 2f);

        canvas.setColorStroke(BRAND);
        canvas.setLineWidth(1.4f);
        canvas.moveTo(left, top - 32f);
        canvas.lineTo(right, top - 32f);
        canvas.stroke();
    }

    private void drawFooter(PdfWriter writer, StatementPdfData data, int totalPages) {
        PdfContentByte canvas = writer.getDirectContent();
        float width = PageSize.A4.getWidth();
        float left = MARGIN;
        float right = width - MARGIN;
        float baseline = 40f;
        boolean arabic = language.isArabic();

        canvas.setColorStroke(RULE);
        canvas.setLineWidth(0.6f);
        canvas.moveTo(left, baseline + 14f);
        canvas.lineTo(right, baseline + 14f);
        canvas.stroke();

        String generated = labels.generated + " " + STAMP.format(data.generatedAt());
        String page = totalPages > 0
                ? labels.page + " " + writer.getPageNumber() + " " + labels.of + " " + totalPages
                : labels.page + " " + writer.getPageNumber();

        text(canvas, generated, 8f, MUTED, arabic ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT,
                arabic ? right : left, baseline);
        text(canvas, page, 8f, MUTED, arabic ? Element.ALIGN_LEFT : Element.ALIGN_RIGHT,
                arabic ? left : right, baseline);
    }

    private static final class Pages {
        private int total;
    }

    private final class Chrome extends PdfPageEventHelper {

        private final Pages pages;
        private final int totalPages;
        private final StatementPdfData data;

        private Chrome(Pages pages, int totalPages, StatementPdfData data) {
            this.pages = pages;
            this.totalPages = totalPages;
            this.data = data;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            pages.total = writer.getPageNumber();
            drawHeader(writer, data);
            drawFooter(writer, data, totalPages);
        }
    }
}
