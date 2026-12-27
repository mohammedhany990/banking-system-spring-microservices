package com.bankingsystem.bankaccount.service;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.bankaccount.entity.BankAccount;
import com.bankingsystem.bankaccount.repository.BankAccountRepo;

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

    private final BankAccountRepo bankAccountRepo;
    private final AccountNumberGenerator accountNumberGenerator;

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        List<BankAccount> accountsWithoutIban = bankAccountRepo.findByIbanIsNull();
        if (accountsWithoutIban.isEmpty()) {
            return;
        }
        for (BankAccount account : accountsWithoutIban) {
            account.setLegacyAccountNumber(account.getAccountNumber());
            String accountNumber = accountNumberGenerator.accountNumberFor(
                    account.getAccountType(), bankAccountRepo.nextAccountNumberSequence());
            account.setAccountNumber(accountNumber);
            account.setIban(accountNumberGenerator.ibanFor(accountNumber));
        }
        bankAccountRepo.saveAll(accountsWithoutIban);
        log.info("Backfilled account number and IBAN for {} accounts", accountsWithoutIban.size());
    }
}
