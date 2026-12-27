package com.bankingsystem.transaction.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

import com.bankingsystem.transaction.dto.UpcomingPayment;
import com.bankingsystem.transaction.entity.ScheduledTransfer;
import com.bankingsystem.transaction.entity.StandingOrder;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.ScheduledTransferRepository;
import com.bankingsystem.transaction.repository.StandingOrderRepository;

import lombok.RequiredArgsConstructor;

/**
 * What the customer has already set up and has not paid yet, soonest first: the transfers they
 * dated and the standing orders that are still running. Nothing is projected or estimated here;
 * every row is a payment that exists.
 */
@Service
@RequiredArgsConstructor
public class UpcomingPaymentService {

    private static final int HOW_MANY = 5;

    private final ScheduledTransferRepository scheduledTransferRepository;
    private final StandingOrderRepository standingOrderRepository;

    public List<UpcomingPayment> next() {
        Long customerId = CallerIdentity.requireCustomerId();
        List<UpcomingPayment> payments = new ArrayList<>();
        for (ScheduledTransfer scheduled : scheduledTransferRepository
                .findByCustomerIdAndStatusOrderByExecuteOnAsc(customerId, ScheduledTransfer.Status.SCHEDULED)) {
            payments.add(new UpcomingPayment(scheduled.getExecuteOn(), scheduled.getAmount(),
                    "SCHEDULED_TRANSFER", scheduled.getDescription(), mask(scheduled.getToAccountNumber())));
        }
        for (StandingOrder order : standingOrderRepository.findByCustomerId(customerId)) {
            if (order.isActive()) {
                payments.add(new UpcomingPayment(order.getNextExecutionDate(), order.getAmount(),
                        "STANDING_ORDER", order.getDescription(), null));
            }
        }
        payments.sort(Comparator.comparing(UpcomingPayment::dueOn));
        return payments.size() > HOW_MANY ? payments.subList(0, HOW_MANY) : payments;
    }

    private String mask(String accountNumber) {
        return accountNumber == null ? null
                : "****" + accountNumber.substring(Math.max(0, accountNumber.length() - 4));
    }
}
