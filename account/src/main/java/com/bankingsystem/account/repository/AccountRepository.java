package com.bankingsystem.account.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.bankingsystem.account.entity.AccountOpeningStatus;
import com.bankingsystem.account.entity.AccountType;
import com.bankingsystem.account.entity.Account;

@Repository
public interface AccountRepository extends JpaRepository<Account, Long> {

    List<Account> findByCustomerId(Long customerId);

    Optional<Account> findByCustomerIdAndAccountType(Long customerId, AccountType accountType);

    boolean existsByAccountNumber(String accountNumber);

    List<Account> findByAccountNumber(String accountNumber);

    List<Account> findByAccountNumberOrLegacyAccountNumber(String accountNumber, String legacyAccountNumber);

    List<Account> findByIbanIsNull();

    @Query(value = "select nextval('account_number_seq')", nativeQuery = true)
    Long nextAccountNumberSequence();

    List<Account> findByAccountType(AccountType accountType);

    List<Account> findByOpeningStatusOrderByIdAsc(AccountOpeningStatus openingStatus);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Account a set a.balance = a.balance + :amount where a.id = :id and a.active = true"
            + " and a.openingStatus = com.bankingsystem.account.entity.AccountOpeningStatus.OPEN")
    int credit(@Param("id") Long id, @Param("amount") BigDecimal amount);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Account a set a.balance = a.balance - :amount where a.id = :id and a.balance >= :amount"
            + " and a.active = true and a.openingStatus = com.bankingsystem.account.entity.AccountOpeningStatus.OPEN")
    int debit(@Param("id") Long id, @Param("amount") BigDecimal amount);
}
