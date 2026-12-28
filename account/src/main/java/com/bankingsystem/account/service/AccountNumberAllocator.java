package com.bankingsystem.account.service;

import java.util.Set;

import org.springframework.stereotype.Component;

import com.bankingsystem.account.entity.AccountType;
import com.bankingsystem.account.exception.InvalidAccountOperationException;
import com.bankingsystem.account.repository.AccountRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Hands out an account number no other account holds. The number is drawn at random, so a
 * clash is a rare accident rather than the next step in a line, and it is caught here before
 * the unique column has to refuse the row.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AccountNumberAllocator {

    private static final int ATTEMPTS = 10;

    private final AccountRepository bankAccountRepository;
    private final AccountNumberGenerator accountNumberGenerator;

    public String allocate(AccountType accountType) {
        return allocate(accountType, Set.of());
    }

    /**
     * For a run that saves its rows at the end, such as the backfill: numbers drawn earlier in
     * the same batch are not in the table yet, so they are passed in and checked too.
     */
    public String allocate(AccountType accountType, Set<String> drawnInThisBatch) {
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            String candidate = accountNumberGenerator.newAccountNumber(accountType);
            if (!drawnInThisBatch.contains(candidate) && !bankAccountRepository.existsByAccountNumber(candidate)) {
                return candidate;
            }
            log.warn("Drew an account number that is already taken (attempt {} of {}); drawing another",
                    attempt, ATTEMPTS);
        }
        throw new InvalidAccountOperationException(
                "No free account number could be drawn just now, please try again");
    }
}
