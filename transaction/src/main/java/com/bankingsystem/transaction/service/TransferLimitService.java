package com.bankingsystem.transaction.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.transaction.dto.TransferLimitResponse;
import com.bankingsystem.transaction.entity.TransferLimit;
import com.bankingsystem.transaction.exception.ForbiddenOperationException;
import com.bankingsystem.transaction.exception.TransferLimitExceededException;
import com.bankingsystem.transaction.helper.BankClock;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.TransactionRepository;
import com.bankingsystem.transaction.repository.TransferLimitRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * A customer's own transfer ceilings, and the check that makes them real. The check runs in this
 * service's transfer path, before the sender is debited, so a caller cannot step around it by
 * using another screen or another endpoint.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TransferLimitService {

    private final TransferLimitRepository transferLimitRepository;
    private final TransactionRepository transactionRepository;
    private final CustomerAccounts customerAccounts;
    private final BankClock bankClock;

    public TransferLimitResponse view() {
        Long customerId = requireCustomer();
        TransferLimit limit = transferLimitRepository.findByCustomerId(customerId).orElse(null);
        BigDecimal daily = limit == null ? null : limit.getDailyLimit();
        BigDecimal monthly = limit == null ? null : limit.getMonthlyLimit();
        LocalDate today = bankClock.today();
        List<Long> accountIds = customerAccounts.idsOf(customerId);
        BigDecimal sentToday = sentBetween(accountIds, bankClock.startOfDay(today),
                bankClock.startOfDay(today.plusDays(1)));
        BigDecimal sentThisMonth = sentBetween(accountIds, bankClock.startOfDay(today.withDayOfMonth(1)),
                bankClock.startOfDay(today.withDayOfMonth(1).plusMonths(1)));
        return new TransferLimitResponse(limit != null && limit.isConfirmTransfers(), daily, monthly, sentToday,
                sentThisMonth,
                daily == null ? null : daily.subtract(sentToday).max(BigDecimal.ZERO),
                monthly == null ? null : monthly.subtract(sentThisMonth).max(BigDecimal.ZERO));
    }

    @Transactional
    public TransferLimitResponse set(BigDecimal dailyLimit, BigDecimal monthlyLimit, boolean confirmTransfers) {
        Long customerId = requireCustomer();
        if (dailyLimit != null && dailyLimit.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("The daily limit must be greater than zero");
        }
        if (monthlyLimit != null && monthlyLimit.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("The monthly limit must be greater than zero");
        }
        if (dailyLimit != null && monthlyLimit != null && monthlyLimit.compareTo(dailyLimit) < 0) {
            throw new IllegalArgumentException("The monthly limit cannot be below the daily limit");
        }
        TransferLimit limit = transferLimitRepository.findByCustomerId(customerId)
                .orElseGet(() -> TransferLimit.builder().customerId(customerId).build());
        limit.setDailyLimit(dailyLimit);
        limit.setMonthlyLimit(monthlyLimit);
        limit.setConfirmTransfers(confirmTransfers);
        limit.setUpdatedAt(LocalDateTime.now());
        TransferLimit saved = transferLimitRepository.saveAndFlush(limit);
        log.info("Transfer limits for customer {} saved as daily {} monthly {} confirm {}",
                customerId, saved.getDailyLimit(), saved.getMonthlyLimit(), saved.isConfirmTransfers());
        return view();
    }

    /**
     * Refuses a transfer that would take the customer past a ceiling they set. Called before the
     * money moves, and only when a ceiling exists: a customer who set none has no ceiling of
     * their own, and this service does not invent one for them.
     */
    public void check(Long customerId, BigDecimal amount) {
        if (customerId == null || amount == null) {
            return;
        }
        TransferLimit limit = transferLimitRepository.findByCustomerId(customerId).orElse(null);
        if (limit == null || (limit.getDailyLimit() == null && limit.getMonthlyLimit() == null)) {
            return;
        }
        LocalDate today = bankClock.today();
        List<Long> accountIds = customerAccounts.idsOf(customerId);
        if (accountIds.isEmpty()) {
            return;
        }
        if (limit.getDailyLimit() != null) {
            BigDecimal sentToday = sentBetween(accountIds, bankClock.startOfDay(today),
                    bankClock.startOfDay(today.plusDays(1)));
            if (sentToday.add(amount).compareTo(limit.getDailyLimit()) > 0) {
                throw new TransferLimitExceededException(TransferLimitExceededException.Period.DAILY,
                        limit.getDailyLimit(), sentToday);
            }
        }
        if (limit.getMonthlyLimit() != null) {
            BigDecimal sentThisMonth = sentBetween(accountIds, bankClock.startOfDay(today.withDayOfMonth(1)),
                    bankClock.startOfDay(today.withDayOfMonth(1).plusMonths(1)));
            if (sentThisMonth.add(amount).compareTo(limit.getMonthlyLimit()) > 0) {
                throw new TransferLimitExceededException(TransferLimitExceededException.Period.MONTHLY,
                        limit.getMonthlyLimit(), sentThisMonth);
            }
        }
    }

    /**
     * A ceiling belongs to a customer. An administrator has no ceilings of their own, and this
     * endpoint is not the way an administrator acts on someone else's.
     */
    private Long requireCustomer() {
        Long customerId = CallerIdentity.customerId();
        if (customerId == null) {
            throw new ForbiddenOperationException("Transfer limits belong to a customer");
        }
        return customerId;
    }

    private BigDecimal sentBetween(List<Long> accountIds, LocalDateTime from, LocalDateTime to) {
        BigDecimal sent = transactionRepository.sumTransferredOut(accountIds, from, to);
        return sent == null ? BigDecimal.ZERO : sent;
    }

}
