package com.bankingsystem.customer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bankingsystem.customer.dto.AddReplyRequest;
import com.bankingsystem.customer.dto.CreateTicketRequest;
import com.bankingsystem.customer.dto.SupportTicketDto;
import com.bankingsystem.customer.entity.ReplyAuthor;
import com.bankingsystem.customer.entity.SupportTicket;
import com.bankingsystem.customer.entity.TicketCategory;
import com.bankingsystem.customer.entity.TicketStatus;
import com.bankingsystem.customer.exception.ForbiddenRequestException;
import com.bankingsystem.customer.exception.RequestStateException;
import com.bankingsystem.customer.helper.ServiceRequestNotifications;
import com.bankingsystem.customer.repository.SupportTicketRepository;
import com.bankingsystem.customer.repository.TicketReplyRepository;
import com.bankingsystem.customer.service.CustomerNotifier;
import com.bankingsystem.customer.service.SupportTicketService;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

@ExtendWith(MockitoExtension.class)
class SupportTicketServiceTest {

    private static final Long CUSTOMER = 7L;

    @Mock
    private SupportTicketRepository supportTicketRepository;

    @Mock
    private TicketReplyRepository ticketReplyRepository;

    @Mock
    private CustomerNotifier notifier;

    private SupportTicketService service;

    @BeforeEach
    void setUp() {
        service = new SupportTicketService(supportTicketRepository, ticketReplyRepository, notifier);
        CallerContext.set(new AuthenticatedCaller("journey", 1L, CUSTOMER, "CUSTOMER"));
    }

    @AfterEach
    void tearDown() {
        CallerContext.clear();
    }

    private void asAdmin() {
        CallerContext.set(new AuthenticatedCaller("admin", 2L, null, "ADMIN"));
    }

    private SupportTicket ticket(TicketStatus status, Long customerId) {
        return ticket(status, customerId, "en");
    }

    private SupportTicket ticket(TicketStatus status, Long customerId, String language) {
        return SupportTicket.builder()
                .id(11L)
                .reference("TKT-2026-000011")
                .customerId(customerId)
                .subject("A payment I did not make")
                .description("There is a payment on my statement I do not recognise.")
                .category(TicketCategory.CARD)
                .status(status)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .language(language)
                .build();
    }

    private AddReplyRequest reply() {
        return AddReplyRequest.builder().body("It is still happening today.").build();
    }

    @Test
    void aReplyOnAResolvedTicketPutsItBackInReview() {
        SupportTicket ticket = ticket(TicketStatus.RESOLVED, CUSTOMER);
        when(supportTicketRepository.findById(11L)).thenReturn(Optional.of(ticket));
        when(supportTicketRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(ticketReplyRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(ticketReplyRepository.findByTicketIdOrderByCreatedAtAsc(11L)).thenReturn(List.of());

        service.addCustomerReply(11L, reply());

        assertEquals(TicketStatus.IN_REVIEW, ticket.getStatus());
        verify(ticketReplyRepository).save(argThat(saved -> saved.getAuthor() == ReplyAuthor.CUSTOMER));
    }

    @Test
    void aReplyOnAClosedTicketIsRefused() {
        when(supportTicketRepository.findById(11L)).thenReturn(Optional.of(ticket(TicketStatus.CLOSED, CUSTOMER)));

        assertThrows(RequestStateException.class, () -> service.addCustomerReply(11L, reply()));
    }

    @Test
    void anotherCustomersTicketIsOutOfReach() {
        when(supportTicketRepository.findById(11L)).thenReturn(Optional.of(ticket(TicketStatus.OPEN, 99L)));

        assertThrows(ForbiddenRequestException.class, () -> service.addCustomerReply(11L, reply()));
    }

    @Test
    void openingATicketRemembersTheLanguageItWasOpenedIn() {
        when(supportTicketRepository.save(any())).thenAnswer(invocation -> {
            SupportTicket saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(11L);
            }
            return saved;
        });

        SupportTicketDto dto = service.open(CreateTicketRequest.builder()
                .subject("A payment I did not make")
                .description("There is a payment on my statement I do not recognise.")
                .category(TicketCategory.CARD)
                .build(), "ar");

        assertEquals("TKT-" + java.time.LocalDate.now().getYear() + "-000011", dto.getReference());
        ArgumentCaptor<SupportTicket> saved = ArgumentCaptor.forClass(SupportTicket.class);
        verify(supportTicketRepository, atLeastOnce()).save(saved.capture());
        assertEquals("ar", saved.getValue().getLanguage());
    }

    @Test
    void aBankReplyReachesTheCustomerWithTheAnswer() {
        SupportTicket ticket = ticket(TicketStatus.OPEN, CUSTOMER);
        when(supportTicketRepository.findById(11L)).thenReturn(Optional.of(ticket));
        when(supportTicketRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(ticketReplyRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        asAdmin();

        service.addBankReply(11L, AddReplyRequest.builder().body("We have reversed the payment.").build());

        ArgumentCaptor<ServiceRequestNotifications.Text> text =
                ArgumentCaptor.forClass(ServiceRequestNotifications.Text.class);
        verify(notifier).notifyCustomer(eq(CUSTOMER), eq("SUPPORT_TICKET"), text.capture());
        assertTrue(text.getValue().message().contains("We have reversed the payment."), text.getValue().message());
        assertTrue(text.getValue().message().contains("TKT-2026-000011"), text.getValue().message());
    }

    @Test
    void resolvingATicketTellsTheCustomer() {
        SupportTicket ticket = ticket(TicketStatus.IN_REVIEW, CUSTOMER);
        when(supportTicketRepository.findById(11L)).thenReturn(Optional.of(ticket));
        when(supportTicketRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        asAdmin();

        service.resolve(11L);

        ArgumentCaptor<ServiceRequestNotifications.Text> text =
                ArgumentCaptor.forClass(ServiceRequestNotifications.Text.class);
        verify(notifier).notifyCustomer(eq(CUSTOMER), eq("SUPPORT_TICKET"), text.capture());
        assertTrue(text.getValue().title().toLowerCase().contains("resolved"), text.getValue().title());
    }

    @Test
    void closingATicketTellsTheCustomer() {
        SupportTicket ticket = ticket(TicketStatus.IN_REVIEW, CUSTOMER);
        when(supportTicketRepository.findById(11L)).thenReturn(Optional.of(ticket));
        when(supportTicketRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        asAdmin();

        service.close(11L);

        ArgumentCaptor<ServiceRequestNotifications.Text> text =
                ArgumentCaptor.forClass(ServiceRequestNotifications.Text.class);
        verify(notifier).notifyCustomer(eq(CUSTOMER), eq("SUPPORT_TICKET"), text.capture());
        assertTrue(text.getValue().title().toLowerCase().contains("closed"), text.getValue().title());
        assertTrue(text.getValue().message().contains("TKT-2026-000011"), text.getValue().message());
    }

    @Test
    void anArabicTicketIsAnsweredInArabic() {
        SupportTicket ticket = ticket(TicketStatus.OPEN, CUSTOMER, "ar");
        when(supportTicketRepository.findById(11L)).thenReturn(Optional.of(ticket));
        when(supportTicketRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(ticketReplyRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        asAdmin();

        service.addBankReply(11L, AddReplyRequest.builder().body("تم إرجاع المبلغ.").build());

        ArgumentCaptor<ServiceRequestNotifications.Text> text =
                ArgumentCaptor.forClass(ServiceRequestNotifications.Text.class);
        verify(notifier).notifyCustomer(eq(CUSTOMER), eq("SUPPORT_TICKET"), text.capture());
        assertTrue(text.getValue().title().contains("رد البنك"), text.getValue().title());
        assertTrue(text.getValue().message().contains("تم إرجاع المبلغ."), text.getValue().message());
    }

    @Test
    void aCustomerReplyDoesNotNotifyAnyone() {
        SupportTicket ticket = ticket(TicketStatus.OPEN, CUSTOMER);
        when(supportTicketRepository.findById(11L)).thenReturn(Optional.of(ticket));
        when(supportTicketRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(ticketReplyRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.addCustomerReply(11L, reply());

        verify(notifier, org.mockito.Mockito.never()).notifyCustomer(any(), any(), any());
    }
}
