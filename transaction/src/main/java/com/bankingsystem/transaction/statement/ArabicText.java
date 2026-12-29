package com.bankingsystem.transaction.statement;

import com.ibm.icu.text.ArabicShaping;
import com.ibm.icu.text.ArabicShapingException;
import com.ibm.icu.text.Bidi;

/**
 * Arabic the way a PDF has to carry it.
 *
 * A PDF draws the glyphs it is given, in the order it is given them: it has no idea that Arabic
 * letters join into context shapes or that a line reads right to left. Handing it the logical
 * string prints disconnected letters in the wrong order, which is the classic broken Arabic PDF.
 *
 * So the text is prepared before it is drawn: every Arabic run is shaped into its contextual
 * presentation forms (with the lam-alef ligature), then the whole line is ordered by the Unicode
 * bidi algorithm for a right-to-left paragraph. Latin words and numbers keep their own order
 * inside the line, which is what makes "رصيد 1,250.00 EGP" come out right.
 *
 * The shaped forms are still real Unicode: a reader that extracts the text gets the presentation
 * forms, and a normalisation pass (NFKC) turns them back into the letters they were typed as.
 *
 * <p><b>The rule for anything that mixes a number with a sign, a currency or a direction-sensitive
 * character: paint it as one unit, do not hand it to this class.</b> Reordering preserves a number only
 * while the characters around it are unambiguous, and a leading minus, a plus or a bare currency word are
 * not: they resolve to the line's direction and move. That produced a debit printed as "15,679.50-" on an
 * Arabic statement, and no isolate or mark fixed it, because the algorithm was doing what it is defined to
 * do. A number and its sign go through {@link StatementTypeface#literalChunk} as one run; a word in the
 * statement's own script goes through {@link StatementTypeface#scriptChunk}. Use {@code phrase()} for
 * sentences, never for a figure that has to read exactly as it was written.
 */
final class ArabicText {

    private ArabicText() {
    }

    /** Arabic script, including the presentation forms shaping produces. */
    static boolean isArabicLetter(char character) {
        return (character >= 0x0600 && character <= 0x06FF)
                || (character >= 0x0750 && character <= 0x077F)
                || (character >= 0x08A0 && character <= 0x08FF)
                || (character >= 0xFB50 && character <= 0xFDFF)
                || (character >= 0xFE70 && character <= 0xFEFF);
    }

    static boolean hasArabic(String text) {
        if (text == null) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            if (isArabicLetter(text.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    /** The line in the order it is painted: shaped, then reordered for its own direction. */
    static String visual(String logical) {
        if (logical == null || logical.isEmpty()) {
            return "";
        }
        String shaped = shape(logical);
        Bidi bidi = new Bidi(shaped, hasArabic(logical) ? Bidi.DIRECTION_RIGHT_TO_LEFT : Bidi.DIRECTION_LEFT_TO_RIGHT);
        // The direction marks do their work in the reordering and are not painted: a control character
        // left in the text layer turns up in whatever a customer copies the statement into.
        bidi.setReorderingOptions(Bidi.OPTION_REMOVE_CONTROLS);
        return bidi.writeReordered(Bidi.DO_MIRRORING);
    }

    /** Shapes the Arabic runs and leaves every other character exactly as it was. */
    static String shape(String logical) {
        StringBuilder out = new StringBuilder(logical.length() + 16);
        StringBuilder run = new StringBuilder();
        for (int i = 0; i < logical.length(); i++) {
            char character = logical.charAt(i);
            if (isArabicLetter(character)) {
                run.append(character);
            } else {
                shapeRun(out, run);
                out.append(character);
            }
        }
        shapeRun(out, run);
        return out.toString();
    }

    private static void shapeRun(StringBuilder out, StringBuilder run) {
        if (run.isEmpty()) {
            return;
        }
        String source = run.toString();
        run.setLength(0);
        try {
            out.append(new ArabicShaping(ArabicShaping.LETTERS_SHAPE
                    | ArabicShaping.LAMALEF_AUTO
                    | ArabicShaping.LENGTH_GROW_SHRINK).shape(source));
        } catch (ArabicShapingException e) {
            out.append(source);
        }
    }
}
