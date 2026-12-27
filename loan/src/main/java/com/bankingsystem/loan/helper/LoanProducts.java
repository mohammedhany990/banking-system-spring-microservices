package com.bankingsystem.loan.helper;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.bankingsystem.loan.entity.LoanProduct;
import com.bankingsystem.loan.exception.LoanValidationException;

/**
 * Which product a request belongs to. The rate always comes from the product the bank publishes,
 * never from the application, and a request that no product covers is refused with the range the
 * bank actually lends.
 */
public final class LoanProducts {

    private LoanProducts() {
    }

    public static LoanProduct choose(List<LoanProduct> products, BigDecimal amount, int termInMonths, String code) {
        List<LoanProduct> offered = products.stream().filter(LoanProducts::isOffered).toList();
        if (offered.isEmpty()) {
            throw new LoanValidationException("The bank is not offering any loan product right now");
        }
        if (code != null && !code.isBlank()) {
            LoanProduct named = offered.stream()
                    .filter(product -> product.getCode().equalsIgnoreCase(code.trim()))
                    .findFirst()
                    .orElseThrow(() -> new LoanValidationException(
                            "There is no loan product called " + code.trim()));
            requireCoverage(named, amount, termInMonths);
            return named;
        }
        return offered.stream()
                .filter(product -> covers(product, amount, termInMonths))
                .min(Comparator.comparing(LoanProduct::getAnnualInterestRate))
                .orElseThrow(() -> new LoanValidationException(noProductMessage(offered, amount, termInMonths)));
    }

    public static boolean covers(LoanProduct product, BigDecimal amount, int termInMonths) {
        return amount.compareTo(product.getMinAmount()) >= 0
                && amount.compareTo(product.getMaxAmount()) <= 0
                && termInMonths >= product.getMinTermMonths()
                && termInMonths <= product.getMaxTermMonths();
    }

    private static void requireCoverage(LoanProduct product, BigDecimal amount, int termInMonths) {
        if (covers(product, amount, termInMonths)) {
            return;
        }
        throw new LoanValidationException(String.format(Locale.ROOT,
                "%s lends from %s to %s over %d to %d months, so %s over %d months does not fit",
                product.getName(), product.getMinAmount().toPlainString(), product.getMaxAmount().toPlainString(),
                product.getMinTermMonths(), product.getMaxTermMonths(), amount.toPlainString(), termInMonths));
    }

    private static String noProductMessage(List<LoanProduct> offered, BigDecimal amount, int termInMonths) {
        LoanProduct widest = offered.stream()
                .min(Comparator.comparing(LoanProduct::getMinAmount))
                .orElseThrow();
        BigDecimal highest = offered.stream().map(LoanProduct::getMaxAmount).max(Comparator.naturalOrder())
                .orElse(BigDecimal.ZERO);
        int longest = offered.stream().mapToInt(LoanProduct::getMaxTermMonths).max().orElse(0);
        return String.format(Locale.ROOT,
                "No loan product covers %s over %d months. The bank lends from %s to %s over up to %d months",
                amount.toPlainString(), termInMonths, widest.getMinAmount().toPlainString(),
                highest.toPlainString(), longest);
    }

    private static boolean isOffered(LoanProduct product) {
        return product.getActive() == null || Boolean.TRUE.equals(product.getActive());
    }
}
