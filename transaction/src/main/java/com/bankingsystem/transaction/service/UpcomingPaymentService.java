package com.bankingsystem.transaction.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

import com.bankingsystem.transaction.dto.UpcomingPayment;
import com.bankingsystem.transaction.entity.ScheduledTransfer;
import com.bankingsystem.transaction.entity.StandingOrder;
import com.bankingsystem.transaction.helper.BankClock;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.ScheduledTransferRepository;
import com.bankingsystem.transaction.repository.StandingOrderRepository;
import com.bankingsystem.transaction.helper.AccountMask;

import lombok.RequiredArgsConstructor;

/**
 * What the customer has already set up and has not paid yet, soonest first: the transfers they
 * dated and the standing orders that are still running. A dated transfer that was meant to go out
 * and did not stays on the list for a month, marked with the reason, because a payment that did not
 * happen is the one the customer most needs to see. Nothing is projected or estimated here; every
 * row is a payment that exists.
 */
@Service
@RequiredArgsConstructor
public class UpcomingPaymentService {

    private static final int HOW_MANY = 5;

    /** How long a transfer that did not go out stays in front of the customer. */
    private static final int FAILED_WINDOW_DAYS = 30;

    private final ScheduledTransferRepository scheduledTransferRepository;
    private final BankClock bankClock;
    private final StandingOrderRepository standingOrderRepository;

    public List<UpcomingPayment> next() {
        Long customerId = CallerIdentity.requireCustomerId();
        List<UpcomingPayment> payments = new ArrayList<>();
        LocalDate failedSince = bankClock.today().minusDays(FAILED_WINDOW_DAYS);
        for (ScheduledTransfer scheduled : scheduledTransferRepository
                .findByCustomerIdAndStatusInOrderByExecuteOnAsc(customerId,
                        List.of(ScheduledTransfer.Status.SCHEDULED, ScheduledTransfer.Status.FAILED))) {
            boolean failed = scheduled.getStatus() == ScheduledTransfer.Status.FAILED;
            if (failed && scheduled.getExecuteOn().isBefore(failedSince)) {
                continue;
            }
            payments.add(new UpcomingPayment(scheduled.getExecuteOn(), scheduled.getAmount(),
                    "SCHEDULED_TRANSFER", failed ? "FAILED" : "PENDING",
                    scheduled.getDescription(), mask(scheduled.getToAccountNumber()),
                    failed ? scheduled.getFailureReason() : null));
        }
        for (StandingOrder order : standingOrderRepository.findByCustomerId(customerId)) {
            if (order.isActive()) {
                payments.add(new UpcomingPayment(order.getNextExecutionDate(), order.getAmount(),
                        "STANDING_ORDER", "PENDING", order.getDescription(), null, null));
            }
        }
        payments.sort(Comparator.comparing(UpcomingPayment::dueOn));
        return payments.size() > HOW_MANY ? payments.subList(0, HOW_MANY) : payments;
    }

    private String mask(String accountNumber) {
        return accountNumber == null ? null
                : AccountMask.of(accountNumber);
    }
}
