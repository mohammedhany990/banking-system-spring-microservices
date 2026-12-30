package com.bankingsystem.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.security.InternalCallToken;
import com.bankingsystem.transaction.client.AccountClient;
import com.bankingsystem.transaction.client.CustomerClient;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.AmountRequest;
import com.bankingsystem.transaction.dto.CreateNotificationDto;
import com.bankingsystem.transaction.dto.CustomerDto;
import com.bankingsystem.transaction.dto.WithdrawRequest;
import com.bankingsystem.transaction.repository.LedgerEntryRepository;
import com.bankingsystem.transaction.repository.LedgerPostingRepository;
import com.bankingsystem.transaction.repository.TransactionRepository;
import com.bankingsystem.transaction.service.LedgerService;
import com.bankingsystem.transaction.statement.StatementPdfService;
import com.bankingsystem.transaction.service.TransactionReservation;
import com.bankingsystem.transaction.service.TransactionService;
import com.bankingsystem.transaction.service.TransferConfirmationService;
import com.bankingsystem.transaction.service.TransferLimitService;

/**
 * A withdrawal that a client retries is the same withdrawal, even when the retry arrives while the
 * first one is still in flight.
 *
 * The request carries an Idempotency-Key for exactly this: a phone on a bad connection sends the
 * request, does not hear the answer, and sends it again. If both copies reach the service at once
 * and both pass the "have I seen this key" check, the account must still be debited once.
 */
@DataJpaTest
@Testcontainers(disabledWithoutDocker = true)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class WithdrawalConcurrencyIT {

    private static final Long ACCOUNT = 701L;
    private static final Long CUSTOMER = 9101L;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    private TransactionRepository transactions;

    @Autowired
    private LedgerEntryRepository entries;

    @Autowired
    private LedgerPostingRepository postings;

    private FakeAccounts accounts;
    private TransactionService service;

    @BeforeEach
    void wire() {
        CallerContext.set(new AuthenticatedCaller("journey", 9001L, CUSTOMER, "CUSTOMER"));
        postings.deleteAll();
        entries.deleteAll();
        transactions.deleteAll();
        accounts = new FakeAccounts();
        accounts.open(ACCOUNT, CUSTOMER, "202600000701", new BigDecimal("1000.00"));
        service = new TransactionService(transactions, accounts, new FakeCustomers(), new FakeNotifications(),
                mock(TransferLimitService.class), mock(TransferConfirmationService.class),
                mock(StatementPdfService.class), new LedgerService(entries, postings),
                new InternalCallToken("a".repeat(40)),
                new TransactionReservation(transactions));
    }

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
    }

    @Test
    void oneRequestKeyDebitsOnceEvenWhenItArrivesFromEveryThreadAtOnce() throws Exception {
        int threads = 8;

        List<String> failures = runConcurrently(threads, index -> service.withdraw(withdrawal("10.00"), "the-same-key"));

        assertTrue(failures.isEmpty(), failures.toString());
        assertEquals(1, accounts.debits(), "the account was debited " + accounts.debits() + " times for one withdrawal");
        assertEquals(0, new BigDecimal("990.00").compareTo(accounts.balance(ACCOUNT)));
        assertEquals(1, transactions.count());
    }

    @Test
    void aRepeatOfAFinishedWithdrawalMovesNoMoneyAndAnswersWithTheFirstOne() {
        service.withdraw(withdrawal("25.00"), "finished-key");
        assertEquals(1, accounts.debits());

        var repeat = service.withdraw(withdrawal("25.00"), "finished-key");

        assertEquals(1, accounts.debits());
        assertEquals(0, new BigDecimal("975.00").compareTo(accounts.balance(ACCOUNT)));
        assertTrue(repeat.getMessage() != null && repeat.getMessage().contains("Duplicate"), repeat.getMessage());
    }

    private WithdrawRequest withdrawal(String amount) {
        return WithdrawRequest.builder()
                .accountId(ACCOUNT)
                .amount(new BigDecimal(amount))
                .description("Cash at the branch")
                .build();
    }

    private interface Attempt {
        void run(int index);
    }

    private List<String> runConcurrently(int attempts, Attempt work) throws InterruptedException {
        int threads = Math.min(attempts, 16);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(attempts);
        List<String> failures = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            int index = i;
            pool.submit(() -> {
                CallerContext.set(new AuthenticatedCaller("journey", 9001L, CUSTOMER, "CUSTOMER"));
                if (index < threads) {
                    ready.countDown();
                }
                try {
                    go.await();
                    work.run(index);
                } catch (Exception failure) {
                    synchronized (failures) {
                        failures.add(index + ": " + failure);
                    }
                } finally {
                    CallerContext.clear();
                    done.countDown();
                }
            });
        }
        assertTrue(ready.await(30, TimeUnit.SECONDS));
        go.countDown();
        assertTrue(done.await(120, TimeUnit.SECONDS));
        pool.shutdownNow();
        return failures;
    }

    private static final class FakeAccounts implements AccountClient {

        private final Map<Long, BigDecimal> balances = new ConcurrentHashMap<>();
        private final Map<Long, Long> owners = new ConcurrentHashMap<>();
        private final Map<Long, String> numbers = new ConcurrentHashMap<>();
        private final AtomicInteger debits = new AtomicInteger();

        void open(Long id, Long customerId, String number, BigDecimal opening) {
            balances.put(id, opening);
            owners.put(id, customerId);
            numbers.put(id, number);
        }

        BigDecimal balance(Long id) {
            return balances.get(id);
        }

        int debits() {
            return debits.get();
        }

        private AccountDto dto(Long id) {
            return AccountDto.builder()
                    .id(id)
                    .customerId(owners.get(id))
                    .accountNumber(numbers.get(id))
                    .balance(balances.get(id))
                    .accountType("CURRENT")
                    .active(true)
                    .build();
        }

        @Override
        public ApiResponse<AccountDto> getAccountById(Long id) {
            return ok(dto(id));
        }

        @Override
        public ApiResponse<List<AccountDto>> byCustomer(Long customerId) {
            return ApiResponse.<List<AccountDto>>builder().success(true).data(List.of()).build();
        }

        @Override
        public ApiResponse<AccountDto> resolveDirectory(String accountNumber) {
            return null;
        }

        @Override
        public ApiResponse<AccountDto> debit(Long id, AmountRequest request) {
            debits.incrementAndGet();
            balances.compute(id, (key, balance) -> {
                if (balance == null || balance.compareTo(request.getAmount()) < 0) {
                    throw new IllegalStateException("Insufficient balance");
                }
                return balance.subtract(request.getAmount());
            });
            return ok(dto(id));
        }

        @Override
        public ApiResponse<AccountDto> credit(Long id, AmountRequest request) {
            return internalCredit(id, request, "test");
        }

        @Override
        public ApiResponse<Long> internalOwner(Long id, String serviceToken) {
            return ApiResponse.<Long>builder().success(true).data(owners.get(id)).build();
        }

        @Override
        public ApiResponse<AccountDto> internalCredit(Long id, AmountRequest request, String serviceToken) {
            balances.compute(id, (key, balance) -> balance == null ? null : balance.add(request.getAmount()));
            return ok(dto(id));
        }

        private <T> ApiResponse<T> ok(T data) {
            return ApiResponse.<T>builder().success(true).data(data).build();
        }
    }

    private static final class FakeCustomers implements CustomerClient {

        @Override
        public ApiResponse<CustomerDto> getCustomerById(Long id) {
            return ApiResponse.<CustomerDto>builder().success(true)
                    .data(CustomerDto.builder().id(id).firstName("Journey").lastName("Tester")
                            .email("journey@example.com").build())
                    .build();
        }

        @Override
        public ApiResponse<CustomerDto> getCustomerByUsername(String username) {
            return getCustomerById(CUSTOMER);
        }
    }

    private static final class FakeNotifications implements NotificationClient {

        @Override
        public ApiResponse<Void> createNotification(CreateNotificationDto dto) {
            return ApiResponse.<Void>builder().success(true).build();
        }

        @Override
        public void sendTransferCode(String serviceToken, com.bankingsystem.transaction.dto.TransferCodeEmailDto dto) {
        }
    }
}
