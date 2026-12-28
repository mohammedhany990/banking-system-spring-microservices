package com.bankingsystem.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Set;

import org.junit.jupiter.api.Test;

import com.bankingsystem.account.entity.AccountType;
import com.bankingsystem.account.exception.InvalidAccountOperationException;
import com.bankingsystem.account.repository.AccountRepository;
import com.bankingsystem.account.service.AccountNumberAllocator;
import com.bankingsystem.account.service.AccountNumberGenerator;

class AccountNumberAllocatorTest {

    private final AccountRepository repository = mock(AccountRepository.class);
    private final AccountNumberAllocator allocator = new AccountNumberAllocator(repository, new AccountNumberGenerator());

    @Test
    void drawsAgainWhenTheFirstNumberIsAlreadyHeld() {
        when(repository.existsByAccountNumber(anyString())).thenReturn(true, true, false);
        String number = allocator.allocate(AccountType.CURRENT);
        assertEquals(17, number.length());
    }

    @Test
    void refusesToHandOutANumberAnotherCallerAlreadyDrewInTheSameBatch() {
        when(repository.existsByAccountNumber(anyString())).thenReturn(false);
        String drawn = allocator.allocate(AccountType.SAVINGS);
        when(repository.existsByAccountNumber(anyString())).thenReturn(false);
        String next = allocator.allocate(AccountType.SAVINGS, Set.of(drawn));
        assertEquals(false, next.equals(drawn));
    }

    @Test
    void givesUpRatherThanReturnAClash() {
        when(repository.existsByAccountNumber(anyString())).thenReturn(true);
        assertThrows(InvalidAccountOperationException.class, () -> allocator.allocate(AccountType.CURRENT));
    }
}
