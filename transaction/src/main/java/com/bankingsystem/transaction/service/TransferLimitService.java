package com.bankingsystem.transaction.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.transaction.client.AccountClient;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.TransferLimitResponse;
import com.bankingsystem.transaction.entity.TransferLimit;
import com.bankingsystem.transaction.exception.ForbiddenOperationException;
import com.bankingsystem.transaction.exception.TransferException;
import com.bankingsystem.transaction.exception.TransferLimitExceededException;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.TransactionRepository;
import com.bankingsystem.transaction.repository.TransferLimitRepository;

import lombok.RequiredArgsConstructor;

/**
 * A customer's own transfer ceilings, and the check that makes them real. The check runs in this
 * service's transfer path, before the sender is debited, so a caller cannot step around it by
 * using another screen or another endpoint.
 */
@Service
@RequiredArgsConstructor
public class TransferLimitService {

    private final TransferLimitRepository transferLimitRepository;
    private final TransactionRepository transactionRepository;
    private final AccountClient accountClient;

    public TransferLimitResponse view() {
        Long customerId = requireCustomer();
        TransferLimit limit = transferLimitRepository.findByCustomerId(customerId).orElse(null);
        BigDecimal daily = limit == null ? null : limit.getDailyLimit();
        BigDecimal monthly = limit == null ? null : limit.getMonthlyLimit();
        LocalDate today = LocalDate.now();
        List<Long> accountIds = accountIdsOf(customerId);
        BigDecimal sentToday = sentBetween(accountIds, today.atStartOfDay(), today.plusDays(1).atStartOfDay());
        BigDecimal sentThisMonth = sentBetween(accountIds, today.withDayOfMonth(1).atStartOfDay(),
                today.withDayOfMonth(1).plusMonths(1).atStartOfDay());
        return new TransferLimitResponse(daily, monthly, sentToday, sentThisMonth,
                daily == null ? null : daily.subtract(sentToday).max(BigDecimal.ZERO),
                monthly == null ? null : monthly.subtract(sentThisMonth).max(BigDecimal.ZERO));
    }

    @Transactional
    public TransferLimitResponse set(BigDecimal dailyLimit, BigDecimal monthlyLimit) {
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
        limit.setUpdatedAt(LocalDateTime.now());
        transferLimitRepository.save(limit);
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
        LocalDate today = LocalDate.now();
        List<Long> accountIds = accountIdsOf(customerId);
        if (accountIds.isEmpty()) {
            return;
        }
        if (limit.getDailyLimit() != null) {
            BigDecimal sentToday = sentBetween(accountIds, today.atStartOfDay(), today.plusDays(1).atStartOfDay());
            if (sentToday.add(amount).compareTo(limit.getDailyLimit()) > 0) {
                throw new TransferLimitExceededException(TransferLimitExceededException.Period.DAILY,
                        limit.getDailyLimit(), sentToday);
            }
        }
        if (limit.getMonthlyLimit() != null) {
            BigDecimal sentThisMonth = sentBetween(accountIds, today.withDayOfMonth(1).atStartOfDay(),
                    today.withDayOfMonth(1).plusMonths(1).atStartOfDay());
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

    /**
     * The customer's accounts, read from the service that owns them. When that service cannot
     * answer, the ceiling cannot be checked, so the transfer is refused rather than let through
     * unchecked.
     */
    private List<Long> accountIdsOf(Long customerId) {
        ApiResponse<List<AccountDto>> response = accountClient.byCustomer(customerId);
        List<AccountDto> accounts = response == null ? null : response.getData();
        if (accounts == null) {
            throw new TransferException("Your accounts could not be read, so your transfer limit could not be checked");
        }
        return accounts.stream().map(AccountDto::getId).toList();
    }
}
