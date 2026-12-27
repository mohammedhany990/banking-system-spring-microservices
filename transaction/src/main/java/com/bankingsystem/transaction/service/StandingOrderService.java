package com.bankingsystem.transaction.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.entity.StandingOrder;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.helper.BankClock;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.StandingOrderRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class StandingOrderService {

    private final StandingOrderRepository standingOrderRepository;
    private final TransactionService transactionService;
    private final BankClock bankClock;

    @Transactional
    public StandingOrder create(Long fromAccountId, Long toAccountId, BigDecimal amount, String description,
            StandingOrder.Frequency frequency, LocalDate firstExecutionDate) {
        Long customerId = CallerIdentity.requireCustomerId();
        if (fromAccountId == null || toAccountId == null || amount == null
                || amount.compareTo(BigDecimal.ZERO) <= 0 || frequency == null || firstExecutionDate == null) {
            throw new InvalidTransactionException(
                    "fromAccountId, toAccountId, positive amount, frequency and first execution date are required");
        }
        if (fromAccountId.equals(toAccountId)) {
            throw new InvalidTransactionException("Standing order must move money between two different accounts");
        }
        if (firstExecutionDate.isBefore(bankClock.today())) {
            throw new InvalidTransactionException("First execution date cannot be in the past");
        }
        AccountDto from = transactionService.getAccountForInternal(fromAccountId);
        CallerIdentity.requireOwnership(from.getCustomerId());
        return standingOrderRepository.save(StandingOrder.builder()
                .customerId(customerId)
                .fromAccountId(fromAccountId)
                .toAccountId(toAccountId)
                .amount(amount)
                .description(description)
                .frequency(frequency)
                .nextExecutionDate(firstExecutionDate)
                .active(true)
                .failureCount(0)
                .build());
    }

    public List<StandingOrder> list() {
        return standingOrderRepository.findByCustomerId(CallerIdentity.requireCustomerId());
    }

    @Transactional
    public void cancel(Long id) {
        StandingOrder order = standingOrderRepository.findById(id)
                .orElseThrow(() -> new InvalidTransactionException("Standing order not found"));
        CallerIdentity.requireOwnership(order.getCustomerId());
        order.setActive(false);
        standingOrderRepository.save(order);
    }

    /**
     * Runs every standing order that is due today. One order failing does not stop the
     * others; the failure is counted and the order moves to its next date.
     */
    @Transactional
    public int executeDue() {
        LocalDate today = bankClock.today();
        List<StandingOrder> due = standingOrderRepository
                .findByActiveTrueAndNextExecutionDateLessThanEqual(today);
        int executed = 0;
        for (StandingOrder order : due) {
            try {
                transactionService.executeStandingOrder(order);
                order.setLastExecutedDate(today);
                order.setNextExecutionDate(advance(order.getNextExecutionDate(), order.getFrequency(), today));
                order.setFailureCount(0);
                executed++;
            } catch (Exception e) {
                log.warn("Standing order {} failed on {} from account {} to account {}", order.getId(),
                        order.getNextExecutionDate(), order.getFromAccountId(), order.getToAccountId(), e);
                order.setFailureCount(order.getFailureCount() + 1);
                order.setNextExecutionDate(advance(order.getNextExecutionDate(), order.getFrequency(), today));
            }
            standingOrderRepository.save(order);
        }
        return executed;
    }

    private LocalDate advance(LocalDate date, StandingOrder.Frequency frequency, LocalDate today) {
        LocalDate next = frequency == StandingOrder.Frequency.WEEKLY ? date.plusWeeks(1) : date.plusMonths(1);
        while (next.isBefore(today)) {
            next = frequency == StandingOrder.Frequency.WEEKLY ? next.plusWeeks(1) : next.plusMonths(1);
        }
        return next;
    }
}
