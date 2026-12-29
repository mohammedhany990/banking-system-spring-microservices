package com.bankingsystem.transaction.service;

import java.math.BigDecimal;
import java.net.InetAddress;
import java.time.LocalDate;
import java.util.List;

import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.security.InternalCall;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.StandingOrderDto;
import com.bankingsystem.transaction.entity.Beneficiary;
import com.bankingsystem.transaction.entity.StandingOrder;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.helper.BankClock;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.BeneficiaryRepository;
import com.bankingsystem.transaction.repository.StandingOrderRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class StandingOrderService {

    static final int MAX_FAILED_ATTEMPTS = 3;

    private static final String INSTANCE = instanceName();

    private final StandingOrderRepository standingOrderRepository;
    private final BeneficiaryRepository beneficiaryRepository;
    private final TransactionService transactionService;
    private final StandingOrderRunner standingOrderRunner;
    private final BankClock bankClock;

    @Transactional
    public StandingOrderDto create(Long fromAccountId, Long toAccountId, String toAccountNumber, BigDecimal amount,
            String description, StandingOrder.Frequency frequency, LocalDate firstExecutionDate) {
        Long customerId = CallerIdentity.requireCustomerId();
        boolean hasDestination = toAccountId != null || (toAccountNumber != null && !toAccountNumber.isBlank());
        if (fromAccountId == null || !hasDestination || amount == null
                || amount.compareTo(BigDecimal.ZERO) <= 0 || frequency == null || firstExecutionDate == null) {
            throw new InvalidTransactionException(
                    "fromAccountId, a destination account, a positive amount, frequency and first execution date"
                            + " are required");
        }
        if (firstExecutionDate.isBefore(bankClock.today())) {
            throw new InvalidTransactionException("First execution date cannot be in the past");
        }
        AccountDto from = transactionService.getAccountForInternal(fromAccountId);
        CallerIdentity.requireOwnership(from.getCustomerId());

        AccountDto destination = resolveDestination(toAccountId, toAccountNumber);
        if (fromAccountId.equals(destination.getId())) {
            throw new InvalidTransactionException("Standing order must move money between two different accounts");
        }
        if (!destination.isActive()) {
            throw new InvalidTransactionException("The destination account is not active");
        }

        StandingOrder order = standingOrderRepository.save(StandingOrder.builder()
                .customerId(customerId)
                .fromAccountId(fromAccountId)
                .toAccountId(destination.getId())
                .toAccountNumber(destination.getAccountNumber())
                .toAccountName(destinationName(customerId, destination))
                .amount(amount)
                .description(description)
                .frequency(frequency)
                .nextExecutionDate(firstExecutionDate)
                .scheduledDay(frequency == StandingOrder.Frequency.MONTHLY ? firstExecutionDate.getDayOfMonth() : null)
                .active(true)
                .failureCount(0)
                .build());
        return toDto(order);
    }

    public List<StandingOrderDto> list() {
        return standingOrderRepository.findByCustomerId(CallerIdentity.requireCustomerId())
                .stream().map(this::toDto).toList();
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
     * Runs every standing order that is due. Each order is claimed before it is paid, so a second
     * instance of the scheduler, or a second run of this method, cannot pay the same order twice.
     */
    public int executeDueAsBank() {
        AuthenticatedCaller previous = CallerContext.current();
        CallerContext.set(new AuthenticatedCaller("service", null, null, InternalCall.ROLE));
        try {
            return executeDue();
        } finally {
            if (previous == null) {
                CallerContext.clear();
            } else {
                CallerContext.set(previous);
            }
        }
    }

    public int executeDue() {
        List<StandingOrder> due = standingOrderRepository
                .findByActiveTrueAndNextExecutionDateLessThanEqual(bankClock.today());
        int executed = 0;
        for (StandingOrder order : due) {
            if (standingOrderRepository.claim(order.getId(), INSTANCE) == 0) {
                log.info("Standing order {} is claimed by another run", order.getId());
                continue;
            }
            if (standingOrderRunner.runClaimed(order.getId())) {
                executed++;
            }
        }
        return executed;
    }

    /**
     * The account a standing order pays. A customer can pay an account they hold, which they read
     * by id, or anyone they saved, which they read by number: the account service answers a number
     * for any caller but a foreign id for its owner only.
     */
    private AccountDto resolveDestination(Long toAccountId, String toAccountNumber) {
        if (toAccountNumber != null && !toAccountNumber.isBlank()) {
            return transactionService.resolveAccountForInternal(toAccountNumber.trim());
        }
        try {
            return transactionService.getAccountForInternal(toAccountId);
        } catch (IllegalStateException e) {
            throw new InvalidTransactionException("That destination account could not be read");
        }
    }

    private String destinationName(Long customerId, AccountDto destination) {
        List<Beneficiary> saved = beneficiaryRepository.findByCustomerIdAndAccountId(customerId, destination.getId());
        if (!saved.isEmpty()) {
            return saved.get(0).getNickname();
        }
        String number = destination.getAccountNumber();
        String tail = number != null && number.length() > 4 ? number.substring(number.length() - 4) : number;
        return "Account ending " + tail;
    }

    private StandingOrderDto toDto(StandingOrder order) {
        return StandingOrderDto.builder()
                .id(order.getId())
                .customerId(order.getCustomerId())
                .fromAccountId(order.getFromAccountId())
                .toAccountId(order.getToAccountId())
                .toAccountNumber(order.getToAccountNumber())
                .toAccountName(order.getToAccountName())
                .amount(order.getAmount())
                .description(order.getDescription())
                .frequency(order.getFrequency())
                .nextExecutionDate(order.getNextExecutionDate())
                .scheduledDay(order.getScheduledDay())
                .lastExecutedDate(order.getLastExecutedDate())
                .active(order.isActive())
                .failureCount(order.getFailureCount())
                .lastFailureReason(order.getLastFailureReason())
                .lastFailureAt(order.getLastFailureAt())
                .build();
    }

    private static String instanceName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "unknown";
        }
    }
}
