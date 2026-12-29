package com.bankingsystem.card;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.bankingsystem.card.entity.Card;
import com.bankingsystem.card.entity.CardNetwork;
import com.bankingsystem.card.entity.CardStatus;
import com.bankingsystem.card.entity.CardType;
import com.bankingsystem.card.entity.LimitPeriod;
import com.bankingsystem.card.repository.CardRepository;

/**
 * The card's row lock, proved rather than assumed.
 *
 * A payment is decided against what the card has already spent this period, and that figure is only
 * true if nothing else can spend between the reading and the writing. Two authorisations that both
 * read before either wrote would both fit under a limit only one of them fits under. The lock is
 * what stops that, so this test holds the lock in one transaction and shows that a second one cannot
 * get in until the first is done.
 */
@DataJpaTest
@Testcontainers(disabledWithoutDocker = true)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CardAuthorisationLockIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    private CardRepository cards;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Card aCard() {
        return cards.save(Card.builder()
                .cardNumber("5299880000004471")
                .cardHolderName("RACE TESTER")
                .expiryDate(LocalDate.of(2029, 9, 30))
                .perTransactionLimit(new BigDecimal("2000.00"))
                .periodLimit(new BigDecimal("5000.00"))
                .periodType(LimitPeriod.MONTHLY)
                .internationalEnabled(false)
                .pinHash("x")
                .pinAttempts(0)
                .cardNetwork(CardNetwork.MASTERCARD)
                .cardType(CardType.DEBIT)
                .status(CardStatus.ACTIVE)
                .accountId(1L)
                .build());
    }

    @Test
    void theSecondAuthorisationWaitsForTheFirstToFinish() throws Exception {
        // Each thread needs a transaction of its own: a template that joined the test's transaction
        // would put both of them inside one, and one transaction cannot block itself, so the test
        // would pass whatever the lock did.
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Card card = template.execute(status -> aCard());
        assertNotNull(card, "the card the test races over");

        AtomicBoolean inside = new AtomicBoolean(false);
        AtomicInteger overlaps = new AtomicInteger(0);
        CountDownLatch firstHasTheCard = new CountDownLatch(1);
        CountDownLatch secondIsTrying = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> template.execute(status -> {
                Card locked = cards.findByIdForAuthorisation(card.getId()).orElseThrow();
                assertNotNull(locked);
                inside.set(true);
                firstHasTheCard.countDown();
                try {
                    // Long enough that a second transaction which is not blocked would be inside
                    // this section at the same time.
                    secondIsTrying.await(5, TimeUnit.SECONDS);
                    Thread.sleep(400);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
                inside.set(false);
                return null;
            }));

            assertTrue(firstHasTheCard.await(5, TimeUnit.SECONDS), "the first transaction took the card");

            var second = pool.submit(() -> template.execute(status -> {
                secondIsTrying.countDown();
                cards.findByIdForAuthorisation(card.getId()).orElseThrow();
                if (inside.get()) {
                    overlaps.incrementAndGet();
                }
                return null;
            }));

            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertEquals(0, overlaps.get(),
                "a second authorisation read the card while the first still held it");
    }
}
