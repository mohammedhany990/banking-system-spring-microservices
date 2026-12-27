package com.bankingsystem.loan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.bankingsystem.loan.entity.LoanProduct;
import com.bankingsystem.loan.exception.LoanValidationException;
import com.bankingsystem.loan.helper.LoanProducts;

class LoanProductsTest {

    private final LoanProduct starter = product("PERSONAL_STARTER", "Starter personal loan", "5000", "50000", 6, 24, 21.75);
    private final LoanProduct personal = product("PERSONAL", "Personal loan", "25000", "400000", 12, 60, 19.50);
    private final LoanProduct mortgage = product("MORTGAGE", "Home finance", "300000", "8000000", 60, 240, 15.50);

    @Test
    void theBankRateOfTheNamedProductIsTheOneUsed() {
        LoanProduct chosen = LoanProducts.choose(List.of(starter, personal, mortgage),
                new BigDecimal("5000"), 12, "personal_starter");
        assertEquals("PERSONAL_STARTER", chosen.getCode());
        assertEquals(21.75, chosen.getAnnualInterestRate());
    }

    @Test
    void withoutANamedProductTheCheapestThatFitsIsChosen() {
        LoanProduct chosen = LoanProducts.choose(List.of(starter, personal, mortgage),
                new BigDecimal("30000"), 24, null);
        assertEquals("PERSONAL", chosen.getCode());
        assertEquals(19.50, chosen.getAnnualInterestRate());
    }

    @Test
    void anAmountBelowEveryProductIsRefused() {
        LoanValidationException refused = assertThrows(LoanValidationException.class,
                () -> LoanProducts.choose(List.of(starter, personal, mortgage), new BigDecimal("1000"), 12, null));
        assertEquals(true, refused.getMessage().contains("1000"));
    }

    @Test
    void aNamedProductThatDoesNotCoverTheRequestIsRefused() {
        assertThrows(LoanValidationException.class,
                () -> LoanProducts.choose(List.of(starter, personal, mortgage),
                        new BigDecimal("5000"), 12, "MORTGAGE"));
    }

    @Test
    void anUnknownProductNameIsRefused() {
        assertThrows(LoanValidationException.class,
                () -> LoanProducts.choose(List.of(starter, personal, mortgage),
                        new BigDecimal("5000"), 12, "STUDENT"));
    }

    @Test
    void aTermBeyondTheProductIsRefused() {
        assertThrows(LoanValidationException.class,
                () -> LoanProducts.choose(List.of(starter, personal, mortgage),
                        new BigDecimal("5000"), 36, "PERSONAL_STARTER"));
    }

    private LoanProduct product(String code, String name, String minAmount, String maxAmount,
            int minTermMonths, int maxTermMonths, double rate) {
        return LoanProduct.builder()
                .code(code)
                .name(name)
                .minAmount(new BigDecimal(minAmount))
                .maxAmount(new BigDecimal(maxAmount))
                .minTermMonths(minTermMonths)
                .maxTermMonths(maxTermMonths)
                .annualInterestRate(rate)
                .active(true)
                .build();
    }
}
