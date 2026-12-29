package com.bankingsystem.transaction.biller;

import java.util.List;

/**
 * The billers the bank pays, with the bank's own name for each in every language it speaks.
 *
 * <p>This is the only copy of those names. The screens print the one for the language they are
 * showing, the sentence on the ledger is written from the same row, and a statement resolves the code
 * a second time when it is read, so an Arabic statement never carries an English biller name.
 */
public final class BillerCatalogue {

    public record Biller(String code, String name, String nameAr) {
    }

    private static final List<Biller> BILLERS = List.of(
            new Biller("ELEC", "Electricity Company", "شركة الكهرباء"),
            new Biller("INTERNET", "Home Internet", "الإنترنت المنزلي"),
            new Biller("MOBILE", "Mobile Top-Up", "شحن رصيد الموبايل"),
            new Biller("WATER", "Water Utility", "شركة المياه"));

    private BillerCatalogue() {
    }

    public static List<Biller> all() {
        return BILLERS;
    }

    public static Biller find(String code) {
        if (code == null) {
            return null;
        }
        String wanted = code.trim().toUpperCase(java.util.Locale.ROOT);
        return BILLERS.stream().filter(biller -> biller.code().equals(wanted)).findFirst().orElse(null);
    }

    /**
     * The name for a code in one language. A code the catalogue does not know is returned as it came,
     * which is what an old row or a biller withdrawn from the catalogue should print.
     */
    public static String name(String code, boolean arabic) {
        Biller biller = find(code);
        if (biller == null) {
            return code;
        }
        return arabic && biller.nameAr() != null && !biller.nameAr().isBlank() ? biller.nameAr() : biller.name();
    }
}
