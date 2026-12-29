package com.bankingsystem.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import com.bankingsystem.transaction.dto.TellerDepositReversalRequest;
import com.bankingsystem.transaction.dto.TellerDepositRequest;
import com.bankingsystem.transaction.dto.TellerDepositView;
import com.bankingsystem.transaction.dto.TransferCodeEmailDto;
import com.bankingsystem.transaction.entity.DepositSource;
import com.bankingsystem.transaction.entity.LedgerEntry;
import com.bankingsystem.transaction.entity.LedgerSide;
import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.entity.TreasuryAccount;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.helper.BankMoney;
import com.bankingsystem.transaction.repository.LedgerEntryRepository;
import com.bankingsystem.transaction.repository.LedgerPostingRepository;
import com.bankingsystem.transaction.repository.TransactionRepository;
import com.bankingsystem.transaction.service.LedgerService;
import com.bankingsystem.transaction.service.TellerDepositService;
import com.bankingsystem.transaction.service.TellerLedger;

@DataJpaTest
@Testcontainers(disabledWithoutDocker = true)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TellerDepositConcurrencyIT {

    private static final Long ACCOUNT = 501L;
    private static final Long CUSTOMER = 9001L;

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
    private LedgerService ledger;
    private TellerDepositService teller;

    @BeforeEach
    void wire() {
        CallerContext.set(new AuthenticatedCaller("teller1", 2L, null, "ADMIN"));
        postings.deleteAll();
        entries.deleteAll();
        transactions.deleteAll();
        accounts = new FakeAccounts();
        accounts.open(ACCOUNT, CUSTOMER, "202600000501", BigDecimal.ZERO);
        ledger = new LedgerService(entries, postings);
        BankMoney bankMoney = new BankMoney(accounts, new FakeCustomers(),
                new InternalCallToken("a".repeat(40)));
        TellerLedger tellerLedger = new TellerLedger(transactions, ledger);
        teller = new TellerDepositService(transactions, bankMoney, tellerLedger, ledger, entries,
                new FakeNotifications());
    }

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
    }

    @Test
    void concurrentDepositsCreditOnceEachAndLeaveEveryEntryBalanced() throws Exception {
        int threads = 16;
        int each = 5;
        List<String> failures = runConcurrently(threads * each, index -> teller.deposit(
                request("10.00", DepositSource.CASH, "BR-" + index), "concurrent-" + index));

        assertTrue(failures.isEmpty(), failures.toString());
        assertEquals(0, new BigDecimal("800.00").compareTo(accounts.balance(ACCOUNT)));
        assertEquals(0, new BigDecimal("800.00").compareTo(ledger.customerNet(ACCOUNT)));
        assertEquals(0, new BigDecimal("800.00").compareTo(
                postings.totalForTreasury(TreasuryAccount.CASH_AT_BRANCH, LedgerSide.DEBIT)));
        assertEquals(threads * each, entries.count());
        for (LedgerEntry entry : entries.findAll()) {
            assertEquals(2, postings.findByEntryId(entry.getId()).size());
            assertEquals(0, postings.totalForEntry(entry.getId(), LedgerSide.DEBIT)
                    .compareTo(postings.totalForEntry(entry.getId(), LedgerSide.CREDIT)));
        }
    }

    @Test
    void oneRequestKeyPostsOnceEvenWhenItArrivesFromEveryThreadAtOnce() throws Exception {
        int threads = 8;
        List<String> failures = runConcurrently(threads, index -> teller.deposit(
                request("10.00", DepositSource.CASH, "BR-1"), "the-same-key"));

        assertTrue(failures.isEmpty(), failures.toString());
        assertEquals(1, entries.count());
        assertEquals(1, transactions.count());
        assertEquals(0, new BigDecimal("10.00").compareTo(accounts.balance(ACCOUNT)));
        assertEquals(0, new BigDecimal("10.00").compareTo(ledger.customerNet(ACCOUNT)));
    }

    @Test
    void aDepositTheAccountRefusesLeavesNoEntryAndNoMoney() {
        accounts.refuseCredits(ACCOUNT);

        assertThrows(RuntimeException.class,
                () -> teller.deposit(request("25.00", DepositSource.CASH, "BR-2"), "refused-1"));

        assertEquals(0, entries.count());
        assertEquals(0, new BigDecimal("0.00").compareTo(accounts.balance(ACCOUNT)));
        Transaction row = transactions.findAll().get(0);
        assertEquals(TransactionStatus.REJECTED, row.getStatus());
    }

    @Test
    void aReversalPostsItsOwnEntryAndTheDepositCanOnlyBeReversedOnce() {
        TellerDepositView posted = teller.deposit(request("100.00", DepositSource.CHEQUE, "CHQ-9911"), "reversal-1");
        assertEquals(0, new BigDecimal("100.00").compareTo(accounts.balance(ACCOUNT)));

        TellerDepositView reversed = teller.reverse(Long.valueOf(posted.getTransactionId()),
                new TellerDepositReversalRequest("The cheque was returned unpaid"));

        assertEquals(0, new BigDecimal("0.00").compareTo(accounts.balance(ACCOUNT)));
        assertEquals(0, new BigDecimal("0.00").compareTo(ledger.customerNet(ACCOUNT)));
        assertEquals(2, entries.count());
        assertEquals(TransactionStatus.REVERSED,
                transactions.findById(Long.valueOf(posted.getTransactionId())).orElseThrow().getStatus());
        assertEquals("CHEQUE", reversed.getSource());
        assertThrows(InvalidTransactionException.class, () -> teller.reverse(
                Long.valueOf(posted.getTransactionId()),
                new TellerDepositReversalRequest("A second attempt")));
        assertEquals(0, new BigDecimal("0.00").compareTo(accounts.balance(ACCOUNT)));
    }

    private TellerDepositRequest request(String amount, DepositSource source, String reference) {
        return TellerDepositRequest.builder()
                .accountId(ACCOUNT)
                .amount(new BigDecimal(amount))
                .source(source)
                .reference(reference)
                .narration("Teller deposit at the branch")
                .build();
    }

    private interface DepositAttempt {
        void run(int index);
    }

    private List<String> runConcurrently(int attempts, DepositAttempt work) throws InterruptedException {
        int threads = Math.min(attempts, 16);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(attempts);
        List<String> failures = new ArrayList<>();
        AtomicInteger started = new AtomicInteger();
        for (int i = 0; i < attempts; i++) {
            int index = i;
            pool.submit(() -> {
                CallerContext.set(new AuthenticatedCaller("teller1", 2L, null, "ADMIN"));
                if (index < threads) {
                    ready.countDown();
                }
                try {
                    go.await();
                    work.run(index);
                    started.incrementAndGet();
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
        private final Set<Long> refusing = ConcurrentHashMap.newKeySet();

        void open(Long id, Long customerId, String number, BigDecimal opening) {
            balances.put(id, opening);
            owners.put(id, customerId);
            numbers.put(id, number);
        }

        void refuseCredits(Long id) {
            refusing.add(id);
        }

        BigDecimal balance(Long id) {
            return balances.get(id);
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
            return numbers.entrySet().stream()
                    .filter(entry -> entry.getValue().equals(accountNumber))
                    .findFirst()
                    .map(entry -> ok(dto(entry.getKey())))
                    .orElse(null);
        }

        @Override
        public ApiResponse<AccountDto> debit(Long id, AmountRequest request) {
            balances.compute(id, (key, balance) -> {
                if (balance == null) {
                    throw new IllegalStateException("No account " + key);
                }
                if (balance.compareTo(request.getAmount()) < 0) {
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
            if (refusing.contains(id)) {
                throw new IllegalStateException("The account service refused the credit");
            }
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
            return getCustomerById(1L);
        }
    }

    private static final class FakeNotifications implements NotificationClient {

        @Override
        public ApiResponse<Void> createNotification(CreateNotificationDto dto) {
            return ApiResponse.<Void>builder().success(true).build();
        }

        @Override
        public void sendTransferCode(String serviceToken, TransferCodeEmailDto dto) {
        }
    }
}
