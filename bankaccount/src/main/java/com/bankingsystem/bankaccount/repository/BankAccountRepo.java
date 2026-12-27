package com.bankingsystem.bankaccount.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.bankingsystem.bankaccount.entity.AccountType;
import com.bankingsystem.bankaccount.entity.BankAccount;

@Repository
public interface BankAccountRepo extends JpaRepository<BankAccount, Long> {

    List<BankAccount> findByCustomerId(Long customerId);

    Optional<BankAccount> findByCustomerIdAndAccountType(Long customerId, AccountType accountType);

    boolean existsByAccountNumber(String accountNumber);

    List<BankAccount> findByAccountNumber(String accountNumber);

    List<BankAccount> findByAccountNumberOrLegacyAccountNumber(String accountNumber, String legacyAccountNumber);

    List<BankAccount> findByIbanIsNull();

    @Query(value = "select nextval('account_number_seq')", nativeQuery = true)
    Long nextAccountNumberSequence();

    List<BankAccount> findByAccountType(AccountType accountType);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update BankAccount a set a.balance = a.balance + :amount where a.id = :id and a.active = true")
    int credit(@Param("id") Long id, @Param("amount") BigDecimal amount);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update BankAccount a set a.balance = a.balance - :amount where a.id = :id and a.balance >= :amount and a.active = true")
    int debit(@Param("id") Long id, @Param("amount") BigDecimal amount);
}
