package com.bankingsystem.account.service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.account.entity.Account;
import com.bankingsystem.account.repository.AccountRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Gives every account that predates the account number format a real account number
 * and IBAN. The old value is kept as the legacy number so that saved beneficiaries and
 * transfers that still quote it keep resolving. Runs once per account and is safe to
 * start again: an account that already has an IBAN is left alone.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AccountNumberBackfill implements ApplicationRunner {

    private final AccountRepository bankAccountRepository;
    private final AccountNumberAllocator accountNumberAllocator;
    private final AccountNumberGenerator accountNumberGenerator;

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        List<Account> accountsWithoutIban = bankAccountRepository.findByIbanIsNull();
        if (accountsWithoutIban.isEmpty()) {
            return;
        }
        Set<String> drawn = new HashSet<>();
        for (Account account : accountsWithoutIban) {
            account.setLegacyAccountNumber(account.getAccountNumber());
            String accountNumber = accountNumberAllocator.allocate(account.getAccountType(), drawn);
            drawn.add(accountNumber);
            account.setAccountNumber(accountNumber);
            account.setIban(accountNumberGenerator.ibanFor(accountNumber));
        }
        bankAccountRepository.saveAll(accountsWithoutIban);
        log.info("Backfilled account number and IBAN for {} accounts", accountsWithoutIban.size());
    }
}
