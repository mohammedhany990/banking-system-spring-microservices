package com.bankingsystem.account.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.bankingsystem.account.entity.AccountApplication;
import com.bankingsystem.account.entity.AccountApplicationStatus;
import com.bankingsystem.account.entity.AccountType;

import jakarta.persistence.LockModeType;

@Repository
public interface AccountApplicationRepository extends JpaRepository<AccountApplication, Long> {

    List<AccountApplication> findByCustomerIdOrderByIdDesc(Long customerId);

    List<AccountApplication> findByStatusOrderBySubmittedAtAsc(AccountApplicationStatus status);

    List<AccountApplication> findByStatusInOrderBySubmittedAtAsc(Collection<AccountApplicationStatus> statuses);

    boolean existsByCustomerIdAndAccountTypeAndStatusIn(Long customerId, AccountType accountType,
            Collection<AccountApplicationStatus> statuses);

    long countByStatusIn(Collection<AccountApplicationStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select application from AccountApplication application where application.id = :id")
    Optional<AccountApplication> findByIdForUpdate(@Param("id") Long id);
}
