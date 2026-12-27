package com.bankingsystem.transaction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.transaction.client.CustomerClient;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.CreateNotificationDto;
import com.bankingsystem.transaction.dto.CustomerDto;
import com.bankingsystem.transaction.dto.TransactionResponse;
import com.bankingsystem.transaction.entity.ScheduledTransfer;
import com.bankingsystem.transaction.exception.InsufficientBalanceException;
import com.bankingsystem.transaction.repository.ScheduledTransferRepository;

/**
 * The defect behind these tests: a scheduled transfer that failed was marked failed and then
 * forgotten, so a rent payment that never went out said nothing to the customer.
 */
@ExtendWith(MockitoExtension.class)
class ScheduledTransferServiceTest {

    private static final Long CUSTOMER = 7L;

    @Mock
    private ScheduledTransferRepository scheduledTransferRepository;

    @Mock
    private TransactionService transactionService;

    @Mock
    private CustomerClient customerClient;

    @Mock
    private NotificationClient notificationClient;

    private ScheduledTransferService service;

    @BeforeEach
    void setUp() {
        service = new ScheduledTransferService(scheduledTransferRepository, transactionService,
                new FailedScheduledTransferNotifier(customerClient, notificationClient));
    }

    private ScheduledTransfer dueTransfer(long id) {
        return ScheduledTransfer.builder()
                .id(id)
                .customerId(CUSTOMER)
                .fromAccountId(1L)
                .toAccountId(2L)
                .toAccountNumber("202600000009")
                .amount(new BigDecimal("75.00"))
                .description("Rent share")
                .executeOn(LocalDate.now())
                .status(ScheduledTransfer.Status.SCHEDULED)
                .build();
    }

    private void theCustomerHasAnEmail() {
        when(customerClient.getCustomerById(CUSTOMER)).thenReturn(ApiResponse.<CustomerDto>builder()
                .success(true)
                .data(CustomerDto.builder().id(CUSTOMER).firstName("Journey").email("journey@example.com").build())
                .build());
    }

    private void theTransfersDueAre(ScheduledTransfer... due) {
        when(scheduledTransferRepository.findByStatusAndExecuteOnLessThanEqual(
                ScheduledTransfer.Status.SCHEDULED, LocalDate.now())).thenReturn(List.of(due));
    }

    @Test
    void aFailedTransferIsMarkedFailedAndTheCustomerIsToldWhy() {
        ScheduledTransfer due = dueTransfer(11L);
        theTransfersDueAre(due);
        when(transactionService.executeScheduledTransfer(due))
                .thenThrow(new InsufficientBalanceException("Insufficient balance"));
        theCustomerHasAnEmail();

        assertEquals(0, service.executeDue());

        assertEquals(ScheduledTransfer.Status.FAILED, due.getStatus());
        assertEquals("INSUFFICIENT_FUNDS", due.getFailureReason());
        assertNull(due.getReferenceNumber());
        ArgumentCaptor<CreateNotificationDto> sent = ArgumentCaptor.forClass(CreateNotificationDto.class);
        verify(notificationClient).createNotification(sent.capture());
        assertEquals("SCHEDULED_TRANSFER_FAILED", sent.getValue().getType());
        assertEquals("INSUFFICIENT_FUNDS", sent.getValue().getReasonCode());
        assertEquals(CUSTOMER, sent.getValue().getCustomerId());
        assertEquals("journey@example.com", sent.getValue().getCustomerEmail());
        assertTrue(sent.getValue().getMessage().contains("75.00"), sent.getValue().getMessage());
        assertTrue(sent.getValue().getMessage().contains("account ****0009"), sent.getValue().getMessage());
        assertTrue(sent.getValue().getMessage().contains("will not be retried"), sent.getValue().getMessage());
    }

    @Test
    void oneFailingTransferDoesNotStopTheNextOne() {
        ScheduledTransfer failing = dueTransfer(11L);
        ScheduledTransfer succeeding = dueTransfer(12L);
        theTransfersDueAre(failing, succeeding);
        when(transactionService.executeScheduledTransfer(failing))
                .thenThrow(new InsufficientBalanceException("Insufficient balance"));
        when(transactionService.executeScheduledTransfer(succeeding))
                .thenReturn(TransactionResponse.builder().referenceNumber("TXN-0000000001").build());
        theCustomerHasAnEmail();

        assertEquals(1, service.executeDue());

        assertEquals(ScheduledTransfer.Status.EXECUTED, succeeding.getStatus());
        assertEquals("TXN-0000000001", succeeding.getReferenceNumber());
        assertEquals(ScheduledTransfer.Status.FAILED, failing.getStatus());
        verify(scheduledTransferRepository, times(2)).save(any(ScheduledTransfer.class));
    }

    @Test
    void aNoticeThatCannotBeSentDoesNotUndoTheFailure() {
        ScheduledTransfer due = dueTransfer(11L);
        theTransfersDueAre(due);
        when(transactionService.executeScheduledTransfer(due))
                .thenThrow(new InsufficientBalanceException("Insufficient balance"));
        theCustomerHasAnEmail();
        when(notificationClient.createNotification(any(CreateNotificationDto.class)))
                .thenThrow(new IllegalStateException("The notification service is down"));

        assertEquals(0, service.executeDue());

        assertEquals(ScheduledTransfer.Status.FAILED, due.getStatus());
        assertEquals("INSUFFICIENT_FUNDS", due.getFailureReason());
        verify(scheduledTransferRepository).save(due);
    }

    @Test
    void aCustomerWithoutAnEmailGetsNoNotice() {
        ScheduledTransfer due = dueTransfer(11L);
        theTransfersDueAre(due);
        when(transactionService.executeScheduledTransfer(due))
                .thenThrow(new InsufficientBalanceException("Insufficient balance"));
        when(customerClient.getCustomerById(CUSTOMER)).thenReturn(ApiResponse.<CustomerDto>builder()
                .success(false)
                .build());

        assertEquals(0, service.executeDue());

        assertEquals(ScheduledTransfer.Status.FAILED, due.getStatus());
        verify(notificationClient, never()).createNotification(any(CreateNotificationDto.class));
    }
}
