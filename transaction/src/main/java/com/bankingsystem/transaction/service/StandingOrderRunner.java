package com.bankingsystem.transaction.service;

import com.bankingsystem.contract.MoneyText;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.contract.ApiFailure;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.transaction.client.CustomerClient;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.CreateNotificationDto;
import com.bankingsystem.transaction.dto.CustomerDto;
import com.bankingsystem.transaction.entity.StandingOrder;
import com.bankingsystem.transaction.helper.BankClock;
import com.bankingsystem.transaction.repository.StandingOrderRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class StandingOrderRunner {

    private final StandingOrderRepository standingOrderRepository;
    private final TransactionService transactionService;
    private final CustomerClient customerClient;
    private final NotificationClient notificationClient;
    private final BankClock bankClock;

    /**
     * One claimed order in its own transaction. The money has already moved by the time the order
     * row is written, so a failure here must not roll back the record of what happened: the run
     * either records the execution or records the failure, and the claim is cleared either way.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean runClaimed(Long id) {
        StandingOrder order = standingOrderRepository.findById(id).orElse(null);
        LocalDate today = bankClock.today();
        if (order == null || !order.isActive() || order.getNextExecutionDate().isAfter(today)) {
            return false;
        }
        try {
            transactionService.executeStandingOrder(order);
            order.setLastExecutedDate(today);
            order.setNextExecutionDate(StandingOrderDates.next(order, order.getNextExecutionDate(), today));
            order.setFailureCount(0);
            order.setLastFailureReason(null);
            order.setLastFailureAt(null);
            clearClaim(order);
            standingOrderRepository.save(order);
            return true;
        } catch (Exception e) {
            int failures = order.getFailureCount() + 1;
            order.setFailureCount(failures);
            order.setLastFailureReason(reasonFor(e));
            order.setLastFailureAt(Instant.now());
            if (failures >= StandingOrderService.MAX_FAILED_ATTEMPTS) {
                order.setActive(false);
                order.setNextExecutionDate(StandingOrderDates.next(order, order.getNextExecutionDate(), today));
            }
            clearClaim(order);
            standingOrderRepository.save(order);
            log.warn("Standing order {} failed ({}/{})", order.getId(), failures,
                    StandingOrderService.MAX_FAILED_ATTEMPTS, e);
            notifyFailure(order);
            return false;
        }
    }

    private void clearClaim(StandingOrder order) {
        order.setClaimedAt(null);
        order.setClaimedBy(null);
    }

    private String reasonFor(Exception failure) {
        if (failure instanceof ApiFailure api) {
            return switch (api.getCode()) {
                case "INSUFFICIENT_FUNDS" -> "there was not enough money in the account";
                case "TRANSFER_LIMIT_EXCEEDED" -> "it is over your transfer limit";
                case "TRANSFER_FAILED" -> "the transfer could not be completed";
                case "ACCOUNT_NOT_FOUND" -> "the account it pays from or to no longer exists";
                default -> api.getMessage();
            };
        }
        return "the bank could not complete the payment";
    }

    /**
     * Which sentence the notice is. The destination is either a name the customer saved or an
     * account number, and the two read differently in a sentence ("for Ahmed" against "to account
     * 1002..."), so they are different notices rather than one with a word swapped in.
     */
    private static String notificationType(boolean retrying, boolean namedDestination) {
        if (retrying) {
            return namedDestination ? "STANDING_ORDER_FAILED" : "STANDING_ORDER_FAILED_ACCOUNT";
        }
        return namedDestination ? "STANDING_ORDER_STOPPED" : "STANDING_ORDER_STOPPED_ACCOUNT";
    }

    private void notifyFailure(StandingOrder order) {
        try {
            ApiResponse<CustomerDto> response = customerClient.getCustomerById(order.getCustomerId());
            CustomerDto customer = response == null ? null : response.getData();
            if (customer == null) {
                return;
            }
            boolean namedDestination = order.getToAccountName() != null;
            String destination = namedDestination ? order.getToAccountName() : order.getToAccountNumber();
            String message = order.isActive()
                    ? "Your standing order of " + MoneyText.amount(order.getAmount()) + " EGP to " + destination
                            + " did not go through: " + order.getLastFailureReason()
                            + ". It will be tried again on the next run, and it stops after "
                            + StandingOrderService.MAX_FAILED_ATTEMPTS + " failed attempts."
                    : "Your standing order of " + MoneyText.amount(order.getAmount()) + " EGP to " + destination
                            + " was stopped after " + order.getFailureCount() + " failed attempts. Last reason: "
                            + order.getLastFailureReason() + ".";
            notificationClient.createNotification(CreateNotificationDto.builder()
                    .customerId(customer.getId())
                    .customerEmail(customer.getEmail())
                    .title(order.isActive() ? "Standing order did not go through" : "Standing order stopped")
                    .type(notificationType(order.isActive(), namedDestination))
                    .message(message)
                    .params(java.util.Map.of(
                            "amount", MoneyText.amount(order.getAmount()),
                            "destination", destination))
                    .build());
        } catch (Exception e) {
            log.warn("Could not tell customer {} that standing order {} failed", order.getCustomerId(), order.getId(), e);
        }
    }
}
