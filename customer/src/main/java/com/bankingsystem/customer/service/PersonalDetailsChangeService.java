package com.bankingsystem.customer.service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.customer.client.NotificationClient;
import com.bankingsystem.customer.client.UserClient;
import com.bankingsystem.customer.dto.CreateDetailsChangeRequest;
import com.bankingsystem.customer.dto.CreateNotificationDto;
import com.bankingsystem.customer.dto.UpdateSignInAddressRequest;
import com.bankingsystem.customer.dto.PersonalDetailsChangeDto;
import com.bankingsystem.customer.entity.ChangeStatus;
import com.bankingsystem.customer.entity.Customer;
import com.bankingsystem.customer.entity.PersonalDetailsChange;
import com.bankingsystem.customer.exception.CustomerAlreadyExistsException;
import com.bankingsystem.customer.exception.CustomerNotFoundException;
import com.bankingsystem.customer.exception.RequestInvalidException;
import com.bankingsystem.customer.exception.RequestNotFoundException;
import com.bankingsystem.customer.exception.RequestStateException;
import com.bankingsystem.customer.exception.SignInAddressUpdateException;
import com.bankingsystem.customer.helper.CallerIdentity;
import com.bankingsystem.customer.helper.DecisionReason;
import com.bankingsystem.customer.repository.CustomerRepository;
import com.bankingsystem.customer.repository.PersonalDetailsChangeRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Changes to the details the bank holds about a person. Nothing is rewritten on the customer
 * record when the request is made: the change is held, with the current value beside the wanted
 * one, until a reviewer approves it.
 */
@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class PersonalDetailsChangeService {

    private final PersonalDetailsChangeRepository personalDetailsChangeRepository;
    private final CustomerRepository customerRepository;
    private final UserClient userClient;
    private final NotificationClient notificationClient;

    public PersonalDetailsChangeDto submit(CreateDetailsChangeRequest request) {
        Long customerId = CallerIdentity.requireCustomer();
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new CustomerNotFoundException("Customer " + customerId + " not found"));

        String email = blankToNull(request.getEmail());
        String phone = blankToNull(request.getPhone());
        String address = blankToNull(request.getAddress());
        if (email == null && phone == null && address == null) {
            throw new RequestInvalidException("Give at least one detail to change");
        }
        if (Objects.equals(email, customer.getEmail()) && Objects.equals(phone, customer.getPhone())
                && Objects.equals(address, customer.getAddress())) {
            throw new RequestInvalidException("Nothing would change: these are the details the bank already holds");
        }

        PersonalDetailsChange saved = personalDetailsChangeRepository.save(PersonalDetailsChange.builder()
                .customerId(customerId)
                .status(ChangeStatus.PENDING)
                .currentEmail(customer.getEmail())
                .currentPhone(customer.getPhone())
                .currentAddress(customer.getAddress())
                .requestedEmail(email)
                .requestedPhone(phone)
                .requestedAddress(address)
                .submittedAt(Instant.now())
                .build());
        saved.setReference(RequestReference.format("PD", saved.getId()));
        return toDto(personalDetailsChangeRepository.save(saved));
    }

    @Transactional(readOnly = true)
    public List<PersonalDetailsChangeDto> mine() {
        Long customerId = CallerIdentity.requireCustomer();
        return personalDetailsChangeRepository.findByCustomerIdOrderBySubmittedAtDesc(customerId)
                .stream().map(this::toDto).toList();
    }

    public PersonalDetailsChangeDto withdraw(Long id) {
        PersonalDetailsChange change = findOrThrow(id);
        CallerIdentity.requireOwnership(change.getCustomerId());
        if (change.getStatus() != ChangeStatus.PENDING) {
            throw new RequestStateException("Only a request still under review can be withdrawn");
        }
        change.setStatus(ChangeStatus.WITHDRAWN);
        change.setDecidedAt(Instant.now());
        change.setDecisionReason(DecisionReason.WITHDRAWN_BY_CUSTOMER);
        return toDto(personalDetailsChangeRepository.save(change));
    }

    public PersonalDetailsChangeDto approve(Long id) {
        CallerIdentity.requireBankWork();
        PersonalDetailsChange change = findOrThrow(id);
        if (change.getStatus() != ChangeStatus.PENDING) {
            throw new RequestStateException("Only a request under review can be approved");
        }
        Customer customer = customerRepository.findById(change.getCustomerId())
                .orElseThrow(() -> new CustomerNotFoundException("Customer " + change.getCustomerId() + " not found"));
        if (change.getRequestedEmail() != null) {
            customerRepository.findByEmail(change.getRequestedEmail()).ifPresent(other -> {
                if (!other.getId().equals(customer.getId())) {
                    throw new CustomerAlreadyExistsException("Another customer already uses that email");
                }
            });
            customer.setEmail(change.getRequestedEmail());
            change.setCurrentEmail(change.getRequestedEmail());
        }
        if (change.getRequestedPhone() != null) {
            customer.setPhone(change.getRequestedPhone());
            change.setCurrentPhone(change.getRequestedPhone());
        }
        if (change.getRequestedAddress() != null) {
            customer.setAddress(change.getRequestedAddress());
            change.setCurrentAddress(change.getRequestedAddress());
        }
        customerRepository.save(customer);

        if (change.getRequestedEmail() != null) {
            syncSignInAddress(customer.getId(), change.getRequestedEmail());
        }

        change.setStatus(ChangeStatus.APPROVED);
        change.setDecidedAt(Instant.now());
        PersonalDetailsChangeDto decided = toDto(personalDetailsChangeRepository.save(change));
        notifyCustomer(change, true);
        return decided;
    }

    public PersonalDetailsChangeDto reject(Long id, String reason) {
        CallerIdentity.requireBankWork();
        PersonalDetailsChange change = findOrThrow(id);
        if (change.getStatus() != ChangeStatus.PENDING) {
            throw new RequestStateException("Only a request under review can be rejected");
        }
        change.setStatus(ChangeStatus.REJECTED);
        change.setDecidedAt(Instant.now());
        change.setDecisionReason(reason == null || reason.isBlank() ? DecisionReason.REJECTED_BY_BANK : reason);
        PersonalDetailsChangeDto decided = toDto(personalDetailsChangeRepository.save(change));
        notifyCustomer(change, false);
        return decided;
    }

    private void syncSignInAddress(Long customerId, String email) {
        try {
            userClient.updateSignInAddress(customerId, new UpdateSignInAddressRequest(email));
        } catch (Exception e) {
            throw new SignInAddressUpdateException(e);
        }
    }

    private void notifyCustomer(PersonalDetailsChange change, boolean approved) {
        Customer customer = customerRepository.findById(change.getCustomerId()).orElse(null);
        if (customer == null) {
            return;
        }
        try {
            notificationClient.createNotification(CreateNotificationDto.builder()
                    .customerId(customer.getId())
                    .customerEmail(customer.getEmail())
                    .title(approved ? "Personal details updated" : "Personal details change rejected")
                    .type("ACCOUNT")
                    .message(approved
                            ? "The bank approved your details change. " + approvedSummary(change)
                            : "The bank rejected your details change. Reason: " + rejectionReason(change))
                    .build());
        } catch (Exception e) {
            log.warn("Could not notify customer {} about details change {}", customer.getId(), change.getId(), e);
        }
    }

    private String rejectionReason(PersonalDetailsChange change) {
        String reason = change.getDecisionReason();
        if (DecisionReason.REJECTED_BY_BANK.equals(reason)) {
            return "the bank rejected it without giving a reason";
        }
        return reason;
    }

    private String approvedSummary(PersonalDetailsChange change) {
        StringBuilder summary = new StringBuilder("Now on your record:");
        if (change.getRequestedEmail() != null) {
            summary.append(" email ").append(change.getRequestedEmail()).append('.');
        }
        if (change.getRequestedPhone() != null) {
            summary.append(" phone ").append(change.getRequestedPhone()).append('.');
        }
        if (change.getRequestedAddress() != null) {
            summary.append(" address ").append(change.getRequestedAddress()).append('.');
        }
        return summary.toString();
    }

    private PersonalDetailsChange findOrThrow(Long id) {
        return personalDetailsChangeRepository.findById(id)
                .orElseThrow(() -> new RequestNotFoundException("Details change " + id + " not found"));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private PersonalDetailsChangeDto toDto(PersonalDetailsChange change) {
        return PersonalDetailsChangeDto.builder()
                .id(change.getId())
                .reference(change.getReference())
                .status(change.getStatus())
                .currentEmail(change.getCurrentEmail())
                .currentPhone(change.getCurrentPhone())
                .currentAddress(change.getCurrentAddress())
                .requestedEmail(change.getRequestedEmail())
                .requestedPhone(change.getRequestedPhone())
                .requestedAddress(change.getRequestedAddress())
                .submittedAt(change.getSubmittedAt())
                .decidedAt(change.getDecidedAt())
                .decisionReason(change.getDecisionReason())
                .build();
    }
}
