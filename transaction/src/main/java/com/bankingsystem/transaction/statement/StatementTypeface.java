package com.bankingsystem.transaction.statement;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;

import com.lowagie.text.Chunk;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Font;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.BaseFont;

/**
 * The two fonts a statement is printed with, both carried inside the jar so a statement never
 * depends on what the server happens to have installed.
 *
 * Arabic goes in Noto Naskh Arabic, which carries the contextual forms the shaper produces.
 * Latin letters, digits and punctuation go in Noto Sans: the Naskh font has no Latin letters at
 * all, so a reference like TXN-4F2A9C1B8E0D would print as empty boxes if it were set in it.
 * A string is therefore split into runs and each run is set in the font that has its characters.
 *
 * The font objects are built per statement rather than shared: a subset font carries state while
 * it is being written, and two statements printed at the same moment must not share it.
 */
final class StatementTypeface {

    private static final String ARABIC_RESOURCE = "/fonts/NotoNaskhArabic-Regular.ttf";
    private static final String LATIN_RESOURCE = "/fonts/NotoSans-Regular.ttf";

    private final BaseFont arabic;
    private final BaseFont latin;

    StatementTypeface() {
        this.arabic = load(ARABIC_RESOURCE, "NotoNaskhArabic-Regular.ttf");
        this.latin = load(LATIN_RESOURCE, "NotoSans-Regular.ttf");
    }

    /** The logical string, shaped and ordered, set as one phrase with the right font per run. */
    Phrase phrase(String logical, float size, Color color) {
        Phrase phrase = new Phrase();
        String visual = ArabicText.visual(logical);
        StringBuilder run = new StringBuilder();
        BaseFont runFont = null;
        for (int i = 0; i < visual.length(); i++) {
            char character = visual.charAt(i);
            BaseFont font = fontFor(character);
            if (font != runFont) {
                append(phrase, run, runFont, size, color);
                runFont = font;
            }
            run.append(character);
        }
        append(phrase, run, runFont, size, color);
        return phrase;
    }

    /**
     * A run drawn exactly as it is written, with no shaping and no reordering: the unit a figure is painted
     * as. Anything that mixes a number with a sign, a currency or another direction-sensitive character
     * belongs here rather than in {@link #phrase}, because the reordering preserves a number only while the
     * characters around it are unambiguous. Latin digits need neither shaping nor ordering, so the string
     * that goes in is the string that is painted.
     */
    Chunk literalChunk(String text, float size, Color color) {
        return new Chunk(text, new Font(latin, size, Font.NORMAL, color));
    }

    /** A word in the statement's own script, shaped and ordered, for use beside a literal run. */
    Chunk scriptChunk(String text, float size, Color color) {
        String visual = ArabicText.visual(text);
        return new Chunk(visual, new Font(hasArabic(text) ? arabic : latin, size, Font.NORMAL, color));
    }

    private boolean hasArabic(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (ArabicText.isArabicLetter(text.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private void append(Phrase phrase, StringBuilder run, BaseFont font, float size, Color color) {
        if (font == null || run.isEmpty()) {
            run.setLength(0);
            return;
        }
        phrase.add(new Chunk(run.toString(), new Font(font, size, Font.NORMAL, color)));
        run.setLength(0);
    }

    private BaseFont fontFor(char character) {
        if (ArabicText.isArabicLetter(character) && arabic.charExists(character)) {
            return arabic;
        }
        if (latin.charExists(character)) {
            return latin;
        }
        return arabic.charExists(character) ? arabic : latin;
    }

    private static BaseFont load(String resource, String name) {
        try (InputStream stream = StatementTypeface.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("The statement font " + resource + " is not on the classpath");
            }
            return BaseFont.createFont(name, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, false,
                    stream.readAllBytes(), null);
        } catch (IOException | DocumentException e) {
            throw new IllegalStateException("The statement font " + resource + " could not be read", e);
        }
    }
}
