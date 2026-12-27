package com.bankingsystem.transaction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.StandingOrderDto;
import com.bankingsystem.transaction.entity.Beneficiary;
import com.bankingsystem.transaction.entity.StandingOrder;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.helper.BankClock;
import com.bankingsystem.transaction.repository.BeneficiaryRepository;
import com.bankingsystem.transaction.repository.StandingOrderRepository;

@ExtendWith(MockitoExtension.class)
class StandingOrderServiceTest {

    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");
    private static final BankClock CLOCK = new BankClock(
            Clock.fixed(Instant.parse("2026-06-15T09:00:00Z"), CAIRO), CAIRO);
    private static final Long CUSTOMER = 7L;
    private static final Long FROM = 100L;
    private static final Long TO = 200L;

    @Mock
    private StandingOrderRepository standingOrderRepository;

    @Mock
    private BeneficiaryRepository beneficiaryRepository;

    @Mock
    private TransactionService transactionService;

    @Mock
    private StandingOrderRunner standingOrderRunner;

    private StandingOrderService service;

    @BeforeEach
    void setUp() {
        service = new StandingOrderService(standingOrderRepository, beneficiaryRepository, transactionService,
                standingOrderRunner, CLOCK);
        CallerContext.set(new AuthenticatedCaller("journey", 1L, CUSTOMER, "CUSTOMER"));
    }

    @AfterEach
    void tearDown() {
        CallerContext.clear();
    }

    private AccountDto account(Long id, Long customerId, String number) {
        return AccountDto.builder().id(id).customerId(customerId).accountNumber(number).active(true).build();
    }

    private StandingOrder due(Long id) {
        return StandingOrder.builder()
                .id(id)
                .customerId(CUSTOMER)
                .fromAccountId(FROM)
                .toAccountId(TO)
                .amount(new BigDecimal("25.00"))
                .frequency(StandingOrder.Frequency.WEEKLY)
                .nextExecutionDate(CLOCK.today())
                .active(true)
                .failureCount(0)
                .build();
    }

    @Test
    void anOrderCanOnlyBeClaimedOnceSoTwoRunsPayItOnce() {
        when(standingOrderRepository.findByActiveTrueAndNextExecutionDateLessThanEqual(any()))
                .thenReturn(List.of(due(1L)));
        when(standingOrderRepository.claim(anyLong(), anyString())).thenReturn(1, 0);
        when(standingOrderRunner.runClaimed(1L)).thenReturn(true);

        assertEquals(1, service.executeDue());
        assertEquals(0, service.executeDue());
        verify(standingOrderRunner).runClaimed(1L);
    }

    @Test
    void aRunThatCannotClaimTheOrderLeavesItAlone() {
        when(standingOrderRepository.findByActiveTrueAndNextExecutionDateLessThanEqual(any()))
                .thenReturn(List.of(due(1L)));
        when(standingOrderRepository.claim(anyLong(), anyString())).thenReturn(0);

        assertEquals(0, service.executeDue());
        verify(standingOrderRunner, never()).runClaimed(anyLong());
    }

    @Test
    void aMonthlyOrderOnTheThirtyFirstStaysOnTheThirtyFirst() {
        StandingOrder order = due(1L);
        order.setFrequency(StandingOrder.Frequency.MONTHLY);
        order.setScheduledDay(31);

        assertEquals(LocalDate.of(2026, 2, 28),
                StandingOrderDates.next(order, LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 1)));
        assertEquals(LocalDate.of(2026, 3, 31),
                StandingOrderDates.next(order, LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 1)));
        assertEquals(LocalDate.of(2026, 4, 30),
                StandingOrderDates.next(order, LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 1)));
    }

    @Test
    void aWeeklyOrderMovesAWeekAtATime() {
        StandingOrder order = due(1L);
        assertEquals(LocalDate.of(2026, 1, 12),
                StandingOrderDates.next(order, LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 6)));
    }

    @Test
    void aDestinationThatDoesNotExistIsRefusedAndNothingIsSaved() {
        when(transactionService.getAccountForInternal(FROM)).thenReturn(account(FROM, CUSTOMER, "1000000001"));
        when(transactionService.getAccountForInternal(TO))
                .thenThrow(new InvalidTransactionException("Account not found for id: " + TO));

        assertThrows(InvalidTransactionException.class, () -> service.create(FROM, TO, null, new BigDecimal("10"),
                "Rent", StandingOrder.Frequency.MONTHLY, LocalDate.now().plusDays(1)));
        verify(standingOrderRepository, never()).save(any());
    }

    @Test
    void aDestinationGivenByNumberIsResolvedAndSaved() {
        when(transactionService.getAccountForInternal(FROM)).thenReturn(account(FROM, CUSTOMER, "1000000001"));
        when(transactionService.resolveAccountForInternal("2000000002")).thenReturn(account(TO, 9L, "2000000002"));
        when(standingOrderRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        StandingOrderDto created = service.create(FROM, null, "2000000002", new BigDecimal("900"), "Rent",
                StandingOrder.Frequency.MONTHLY, LocalDate.now().plusDays(1));

        assertEquals(TO, created.getToAccountId());
        assertEquals("2000000002", created.getToAccountNumber());
    }

    @Test
    void theDestinationIsRecordedOnTheOrderSoTheCardCanShowIt() {
        when(transactionService.getAccountForInternal(FROM)).thenReturn(account(FROM, CUSTOMER, "1000000001"));
        when(transactionService.getAccountForInternal(TO)).thenReturn(account(TO, 9L, "2000000002"));
        when(beneficiaryRepository.findByCustomerIdAndAccountId(CUSTOMER, TO))
                .thenReturn(List.of(Beneficiary.builder().customerId(CUSTOMER).accountId(TO)
                        .accountNumber("2000000002").nickname("Landlord").build()));
        when(standingOrderRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        StandingOrderDto created = service.create(FROM, TO, null, new BigDecimal("900"), "Rent",
                StandingOrder.Frequency.MONTHLY, LocalDate.of(LocalDate.now().getYear() + 1, 1, 31));

        assertEquals("Landlord", created.getToAccountName());
        assertEquals("2000000002", created.getToAccountNumber());
        assertEquals(31, created.getScheduledDay());
    }
}
