package com.bankingsystem.customer.service;

import org.springframework.stereotype.Component;

import com.bankingsystem.customer.client.NotificationClient;
import com.bankingsystem.customer.dto.CreateNotificationDto;
import com.bankingsystem.customer.entity.Customer;
import com.bankingsystem.customer.helper.ServiceRequestNotifications;
import com.bankingsystem.customer.repository.CustomerRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Tells a customer something happened to their request. A notification that cannot be sent must
 * never undo the decision it reports, so a failure is logged and the caller carries on.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CustomerNotifier {

    private final CustomerRepository customerRepository;
    private final NotificationClient notificationClient;

    public void notifyCustomer(Long customerId, String type, ServiceRequestNotifications.Text text) {
        try {
            Customer customer = customerRepository.findById(customerId).orElse(null);
            if (customer == null) {
                log.warn("Nothing to notify for customer {}: no such customer", customerId);
                return;
            }
            notificationClient.createNotification(CreateNotificationDto.builder()
                    .customerId(customer.getId())
                    .customerEmail(customer.getEmail())
                    .type(type)
                    .title(text.title())
                    .message(text.message())
                    .build());
        } catch (Exception e) {
            log.error("Failed to send notification for customer {}", customerId, e);
        }
    }
}
