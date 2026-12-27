package com.bankingsystem.account;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import com.bankingsystem.account.entity.AccountOpeningStatus;
import com.bankingsystem.account.entity.AccountType;
import com.bankingsystem.account.entity.Account;
import com.bankingsystem.account.repository.AccountRepository;

@DataJpaTest
class AccountRepositoryTest {

    @Autowired
    private AccountRepository repo;

    private Account account(String balance) {
        return repo.save(Account.builder()
                .customerId(1L)
                .accountNumber("2026TEST" + balance)
                .balance(new BigDecimal(balance))
                .accountType(AccountType.SAVINGS)
                .active(true)
                .build());
    }

    @Test
    void creditAddsAtomically() {
        Account a = account("100.00");
        assertEquals(1, repo.credit(a.getId(), new BigDecimal("25.50")));
        assertEquals(0, new BigDecimal("125.50").compareTo(repo.findById(a.getId()).get().getBalance()));
    }

    @Test
    void debitSubtractsWhenFundsSufficient() {
        Account a = account("100.00");
        assertEquals(1, repo.debit(a.getId(), new BigDecimal("40")));
        assertEquals(0, new BigDecimal("60.00").compareTo(repo.findById(a.getId()).get().getBalance()));
    }

    @Test
    void debitRefusesToGoNegative() {
        Account a = account("50.00");
        assertEquals(0, repo.debit(a.getId(), new BigDecimal("50.01")));
        assertEquals(0, new BigDecimal("50.00").compareTo(repo.findById(a.getId()).get().getBalance()));
    }

    @Test
    void debitAndCreditRefuseAnAccountStillBeingOpened() {
        Account a = account("100.00");
        a.setOpeningStatus(AccountOpeningStatus.PENDING_REVIEW);
        repo.save(a);
        assertEquals(0, repo.debit(a.getId(), new BigDecimal("1")));
        assertEquals(0, repo.credit(a.getId(), new BigDecimal("1")));
        assertEquals(0, new BigDecimal("100.00").compareTo(repo.findById(a.getId()).get().getBalance()));
    }

    @Test
    void debitAndCreditRefuseInactiveAccounts() {
        Account a = account("100.00");
        a.setActive(false);
        repo.save(a);
        assertEquals(0, repo.debit(a.getId(), new BigDecimal("1")));
        assertEquals(0, repo.credit(a.getId(), new BigDecimal("1")));
    }
}
