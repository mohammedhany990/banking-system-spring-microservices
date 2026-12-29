package com.bankingsystem.customer.service;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.customer.dto.AddReplyRequest;
import com.bankingsystem.customer.dto.CreateTicketRequest;
import com.bankingsystem.customer.dto.SupportTicketDto;
import com.bankingsystem.customer.dto.TicketDetailDto;
import com.bankingsystem.customer.dto.TicketReplyDto;
import com.bankingsystem.customer.entity.ReplyAuthor;
import com.bankingsystem.customer.entity.SupportTicket;
import com.bankingsystem.customer.entity.TicketReply;
import com.bankingsystem.customer.entity.TicketStatus;
import com.bankingsystem.customer.exception.RequestNotFoundException;
import com.bankingsystem.customer.exception.RequestStateException;
import com.bankingsystem.customer.helper.CallerIdentity;
import com.bankingsystem.customer.helper.RequestLanguage;
import com.bankingsystem.customer.helper.ServiceRequestNotifications;
import com.bankingsystem.customer.repository.SupportTicketRepository;
import com.bankingsystem.customer.repository.TicketReplyRepository;

import lombok.RequiredArgsConstructor;

/**
 * Complaints and questions: the customer opens one and gets a reference, follows its status, and
 * adds replies. A reply on a resolved ticket puts it back in front of the bank rather than being
 * swallowed by a closed case. Whenever the bank answers, resolves or closes a ticket the customer
 * hears about it in the language the ticket was opened in, instead of having to reload the page.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SupportTicketService {

    private static final String NOTIFICATION_TYPE = "SUPPORT_TICKET";

    private final SupportTicketRepository supportTicketRepository;
    private final TicketReplyRepository ticketReplyRepository;
    private final CustomerNotifier customerNotifier;

    public SupportTicketDto open(CreateTicketRequest request, String acceptLanguage) {
        Long customerId = CallerIdentity.requireCustomer();
        Instant now = Instant.now();
        SupportTicket saved = supportTicketRepository.save(SupportTicket.builder()
                .customerId(customerId)
                .subject(request.getSubject().trim())
                .description(request.getDescription().trim())
                .category(request.getCategory())
                .status(TicketStatus.OPEN)
                .createdAt(now)
                .updatedAt(now)
                .language(RequestLanguage.of(acceptLanguage))
                .build());
        saved.setReference(RequestReference.format("TKT", saved.getId()));
        return toDto(supportTicketRepository.save(saved));
    }

    @Transactional(readOnly = true)
    public List<SupportTicketDto> mine() {
        Long customerId = CallerIdentity.requireCustomer();
        return supportTicketRepository.findByCustomerIdOrderByCreatedAtDesc(customerId)
                .stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public TicketDetailDto detail(Long id) {
        SupportTicket ticket = findOrThrow(id);
        CallerIdentity.requireOwnership(ticket.getCustomerId());
        return detailOf(ticket);
    }

    private TicketDetailDto detailOf(SupportTicket ticket) {
        return TicketDetailDto.builder()
                .ticket(toDto(ticket))
                .replies(ticketReplyRepository.findByTicketIdOrderByCreatedAtAsc(ticket.getId())
                        .stream().map(this::toReplyDto).toList())
                .build();
    }

    public TicketDetailDto addCustomerReply(Long id, AddReplyRequest request) {
        SupportTicket ticket = findOrThrow(id);
        CallerIdentity.requireOwnership(ticket.getCustomerId());
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new RequestStateException("This ticket is closed. Open a new one and quote its reference");
        }
        reply(ticket, ReplyAuthor.CUSTOMER, request.getBody());
        if (ticket.getStatus() == TicketStatus.RESOLVED) {
            ticket.setStatus(TicketStatus.IN_REVIEW);
        }
        supportTicketRepository.save(ticket);
        return detail(id);
    }

    public TicketDetailDto addBankReply(Long id, AddReplyRequest request) {
        CallerIdentity.requireBankWork();
        SupportTicket ticket = findOrThrow(id);
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new RequestStateException("This ticket is closed");
        }
        reply(ticket, ReplyAuthor.BANK, request.getBody());
        ticket.setStatus(TicketStatus.IN_REVIEW);
        SupportTicket saved = supportTicketRepository.save(ticket);
        customerNotifier.notifyCustomer(saved.getCustomerId(), NOTIFICATION_TYPE,
                ServiceRequestNotifications.ticketAnswered(saved.getReference(), saved.getSubject(),
                        request.getBody().trim(), saved.getLanguage()));
        return detailOf(saved);
    }

    public SupportTicketDto resolve(Long id) {
        CallerIdentity.requireBankWork();
        SupportTicket ticket = findOrThrow(id);
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new RequestStateException("This ticket is closed");
        }
        ticket.setStatus(TicketStatus.RESOLVED);
        ticket.setUpdatedAt(Instant.now());
        SupportTicket saved = supportTicketRepository.save(ticket);
        customerNotifier.notifyCustomer(saved.getCustomerId(), NOTIFICATION_TYPE,
                ServiceRequestNotifications.ticketResolved(saved.getReference(), saved.getSubject(),
                        saved.getLanguage()));
        return toDto(saved);
    }

    public SupportTicketDto close(Long id) {
        CallerIdentity.requireBankWork();
        SupportTicket ticket = findOrThrow(id);
        ticket.setStatus(TicketStatus.CLOSED);
        ticket.setUpdatedAt(Instant.now());
        SupportTicket saved = supportTicketRepository.save(ticket);
        customerNotifier.notifyCustomer(saved.getCustomerId(), NOTIFICATION_TYPE,
                ServiceRequestNotifications.ticketClosed(saved.getReference(), saved.getSubject(),
                        saved.getLanguage()));
        return toDto(saved);
    }

    private void reply(SupportTicket ticket, ReplyAuthor author, String body) {
        ticketReplyRepository.save(TicketReply.builder()
                .ticketId(ticket.getId())
                .author(author)
                .body(body.trim())
                .createdAt(Instant.now())
                .build());
        ticket.setUpdatedAt(Instant.now());
    }

    private SupportTicket findOrThrow(Long id) {
        return supportTicketRepository.findById(id)
                .orElseThrow(() -> new RequestNotFoundException("Ticket " + id + " not found"));
    }

    private SupportTicketDto toDto(SupportTicket ticket) {
        return SupportTicketDto.builder()
                .id(ticket.getId())
                .reference(ticket.getReference())
                .subject(ticket.getSubject())
                .description(ticket.getDescription())
                .category(ticket.getCategory())
                .status(ticket.getStatus())
                .createdAt(ticket.getCreatedAt())
                .updatedAt(ticket.getUpdatedAt())
                .build();
    }

    private TicketReplyDto toReplyDto(TicketReply reply) {
        return TicketReplyDto.builder()
                .id(reply.getId())
                .author(reply.getAuthor())
                .body(reply.getBody())
                .createdAt(reply.getCreatedAt())
                .build();
    }
}
