package com.bankingsystem.transaction.service;

import com.bankingsystem.contract.MoneyText;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.stereotype.Service;

import com.bankingsystem.contract.ApiFailure;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.transaction.client.CustomerClient;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.CreateNotificationDto;
import com.bankingsystem.transaction.dto.CustomerDto;
import com.bankingsystem.transaction.helper.AccountMask;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Tells a customer that a transfer they dated for later did not go out, and why. The reason
 * travels as the same stable code the rest of the API answers with, so the screen can say it in
 * the reader's language instead of showing the server's English sentence. Nothing here may undo
 * the record of the transfer itself: a notice that cannot be sent is logged and dropped.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FailedScheduledTransferNotifier {

    private static final String NOTIFICATION_TYPE = "SCHEDULED_TRANSFER_FAILED";

    private static final String TITLE = "Scheduled transfer did not go out";

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH);

    private final CustomerClient customerClient;
    private final NotificationClient notificationClient;

    /**
     * @param destination the account the money was going to, already masked for the customer's
     *                    eyes
     * @param dueOn       the day the money was meant to leave
     * @param reasonCode  why it failed, as the code a screen translates
     */
    public void scheduledTransferFailed(Long customerId, BigDecimal amount, String destination, LocalDate dueOn,
            String reasonCode) {
        String message = sentence(amount, destination, dueOn);
        try {
            CustomerDto customer = customer(customerId);
            if (customer == null || customer.getEmail() == null || customer.getEmail().isBlank()) {
                log.error("No customer record with an email for customer {}; the failed-transfer notice was not sent",
                        customerId);
                return;
            }
            notificationClient.createNotification(CreateNotificationDto.builder()
                    .customerId(customer.getId())
                    .customerEmail(customer.getEmail())
                    .title(TITLE)
                    .message(message)
                    .type(NOTIFICATION_TYPE)
                    .reasonCode(reasonCode)
                    .build());
        } catch (Exception e) {
            log.error("The failed-transfer notice for customer {} could not be sent: {}", customerId, e.toString());
        }
    }

    /**
     * What the customer reads: what did not go out, on which day, and that nothing will happen on
     * its own from here. A dated transfer is sent once, so the sentence must not promise a retry.
     */
    private String sentence(BigDecimal amount, String destination, LocalDate dueOn) {
        return "Your scheduled transfer of " + MoneyText.amount(amount)
                + " EGP to " + destination + " did not go out on " + dueOn.format(DAY)
                + ". It has not been sent and will not be retried; set it up again when you are ready.";
    }

    /** The stable code that says why a scheduled transfer failed, for a screen to translate. */
    public String reasonCode(Exception failure) {
        return failure instanceof ApiFailure apiFailure ? apiFailure.getCode() : "TRANSFER_FAILED";
    }

    /** The last four digits, so a notice never repeats a whole account number. */
    public static String masked(String accountNumber) {
        if (accountNumber == null || accountNumber.length() <= 4) {
            return "your account";
        }
        return "account " + AccountMask.of(accountNumber);
    }

    private CustomerDto customer(Long customerId) {
        ApiResponse<CustomerDto> response = customerClient.getCustomerById(customerId);
        return response == null || !response.isSuccess() ? null : response.getData();
    }
}
