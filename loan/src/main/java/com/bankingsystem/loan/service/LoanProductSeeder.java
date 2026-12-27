package com.bankingsystem.loan.service;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.bankingsystem.loan.entity.LoanProduct;
import com.bankingsystem.loan.repository.LoanProductRepository;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class LoanProductSeeder implements ApplicationRunner {

    private final LoanProductRepository loanProductRepository;

    @Override
    public void run(ApplicationArguments args) {
        if (loanProductRepository.count() > 0) {
            return;
        }
        loanProductRepository.saveAll(List.of(
                product("PERSONAL_STARTER", "Starter personal loan", "5000", "50000", 6, 24, 21.75),
                product("PERSONAL", "Personal loan", "25000", "400000", 12, 60, 19.50),
                product("AUTO", "Car finance", "100000", "1500000", 12, 84, 17.25),
                product("MORTGAGE", "Home finance", "300000", "8000000", 60, 240, 15.50)));
    }

    private LoanProduct product(String code, String name, String minAmount, String maxAmount,
            int minTermMonths, int maxTermMonths, double annualInterestRate) {
        return LoanProduct.builder()
                .code(code)
                .name(name)
                .minAmount(new BigDecimal(minAmount))
                .maxAmount(new BigDecimal(maxAmount))
                .minTermMonths(minTermMonths)
                .maxTermMonths(maxTermMonths)
                .annualInterestRate(annualInterestRate)
                .active(true)
                .build();
    }
}
