package com.bankingsystem.customer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bankingsystem.customer.client.NotificationClient;
import com.bankingsystem.customer.dto.CreateNotificationDto;
import com.bankingsystem.customer.entity.Customer;
import com.bankingsystem.customer.helper.ServiceRequestNotifications;
import com.bankingsystem.customer.repository.CustomerRepository;
import com.bankingsystem.customer.service.CustomerNotifier;

@ExtendWith(MockitoExtension.class)
class CustomerNotifierTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private NotificationClient notificationClient;

    private CustomerNotifier notifier() {
        return new CustomerNotifier(customerRepository, notificationClient);
    }

    @Test
    void theNotificationGoesToTheCustomersOwnAddress() {
        when(customerRepository.findById(7L)).thenReturn(Optional.of(
                Customer.builder().id(7L).email("journey@example.com").username("journey").build()));

        notifier().notifyCustomer(7L, "SUPPORT_TICKET",
                new ServiceRequestNotifications.Text("Title", "Body"));

        ArgumentCaptor<CreateNotificationDto> sent = ArgumentCaptor.forClass(CreateNotificationDto.class);
        verify(notificationClient).createNotification(sent.capture());
        org.junit.jupiter.api.Assertions.assertEquals("journey@example.com", sent.getValue().getCustomerEmail());
        org.junit.jupiter.api.Assertions.assertEquals("SUPPORT_TICKET", sent.getValue().getType());
    }

    @Test
    void aCustomerThatIsGoneIsNotNotified() {
        when(customerRepository.findById(7L)).thenReturn(Optional.empty());

        notifier().notifyCustomer(7L, "SUPPORT_TICKET",
                new ServiceRequestNotifications.Text("Title", "Body"));

        verify(notificationClient, never()).createNotification(any());
    }

    @Test
    void aNotificationServiceThatIsDownDoesNotUndoTheDecision() {
        when(customerRepository.findById(7L)).thenReturn(Optional.of(
                Customer.builder().id(7L).email("journey@example.com").build()));
        when(notificationClient.createNotification(any())).thenThrow(new RuntimeException("down"));

        assertDoesNotThrow(() -> notifier().notifyCustomer(7L, "CHEQUE_BOOK",
                new ServiceRequestNotifications.Text("Title", "Body")));
    }
}
