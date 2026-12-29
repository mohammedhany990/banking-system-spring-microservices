package com.bankingsystem.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.bankingsystem.account.entity.AccountApplication;
import com.bankingsystem.account.entity.AccountApplicationStatus;
import com.bankingsystem.account.entity.AccountType;
import com.bankingsystem.account.entity.Account;
import com.bankingsystem.account.repository.AccountApplicationRepository;
import com.bankingsystem.account.repository.AccountRepository;

@DataJpaTest
@Testcontainers(disabledWithoutDocker = true)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class AccountConcurrencyIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    private AccountRepository repo;

    @Autowired
    private AccountApplicationRepository applications;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void concurrentDebitsNeverDriveBalanceNegative() throws InterruptedException {
        AccountApplication application = applications.save(AccountApplication.builder()
                .customerId(1L)
                .fullName("Race Tester")
                .nationalId("29001011234567")
                .dateOfBirth(LocalDate.of(1990, 1, 1))
                .address("1 Race Street")
                .contactPhone("01000000000")
                .accountType(AccountType.CURRENT)
                .status(AccountApplicationStatus.APPROVED)
                .submittedAt(Instant.now())
                .decidedAt(Instant.now())
                .reviewedBy("operator.sara")
                .build());
        Account account = repo.save(Account.builder()
                .customerId(1L)
                .accountNumber("2026RACE0001")
                .balance(new BigDecimal("100"))
                .accountType(AccountType.CURRENT)
                .active(true)
                .applicationId(application.getId())
                .build());

        int threads = 32;
        int attempts = 200;
        BigDecimal one = new BigDecimal("1");
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(attempts);
        CountDownLatch go = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(attempts);
        AtomicInteger succeeded = new AtomicInteger();
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        for (int i = 0; i < attempts; i++) {
            pool.submit(() -> {
                ready.countDown();
                try {
                    go.await();
                    int updated = tx.execute(status -> repo.debit(account.getId(), one));
                    if (updated == 1) {
                        succeeded.incrementAndGet();
                    }
                } catch (Exception ignored) {
                } finally {
                    done.countDown();
                }
            });
        }

        assertTrue(ready.await(30, TimeUnit.SECONDS));
        go.countDown();
        assertTrue(done.await(120, TimeUnit.SECONDS));
        pool.shutdown();

        assertEquals(100, succeeded.get());
        BigDecimal balance = repo.findById(account.getId()).get().getBalance();
        assertEquals(0, BigDecimal.ZERO.compareTo(balance));
    }
}
