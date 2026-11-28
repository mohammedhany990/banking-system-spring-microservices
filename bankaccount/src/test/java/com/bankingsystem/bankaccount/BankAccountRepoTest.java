package com.bankingsystem.bankaccount;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import com.bankingsystem.bankaccount.entity.AccountType;
import com.bankingsystem.bankaccount.entity.BankAccount;
import com.bankingsystem.bankaccount.repository.BankAccountRepo;

@DataJpaTest
class BankAccountRepoTest {

    @Autowired
    private BankAccountRepo repo;

    private BankAccount account(String balance) {
        return repo.save(BankAccount.builder()
                .customerId(1L)
                .accountNumber("2026TEST" + balance)
                .balance(new BigDecimal(balance))
                .accountType(AccountType.SAVINGS)
                .active(true)
                .build());
    }

    @Test
    void creditAddsAtomically() {
        BankAccount a = account("100.00");
        assertEquals(1, repo.credit(a.getId(), new BigDecimal("25.50")));
        assertEquals(0, new BigDecimal("125.50").compareTo(repo.findById(a.getId()).get().getBalance()));
    }

    @Test
    void debitSubtractsWhenFundsSufficient() {
        BankAccount a = account("100.00");
        assertEquals(1, repo.debit(a.getId(), new BigDecimal("40")));
        assertEquals(0, new BigDecimal("60.00").compareTo(repo.findById(a.getId()).get().getBalance()));
    }

    @Test
    void debitRefusesToGoNegative() {
        BankAccount a = account("50.00");
        assertEquals(0, repo.debit(a.getId(), new BigDecimal("50.01")));
        assertEquals(0, new BigDecimal("50.00").compareTo(repo.findById(a.getId()).get().getBalance()));
    }

    @Test
    void debitAndCreditRefuseInactiveAccounts() {
        BankAccount a = account("100.00");
        a.setActive(false);
        repo.save(a);
        assertEquals(0, repo.debit(a.getId(), new BigDecimal("1")));
        assertEquals(0, repo.credit(a.getId(), new BigDecimal("1")));
    }
}
