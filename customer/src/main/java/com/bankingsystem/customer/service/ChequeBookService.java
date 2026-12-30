package com.bankingsystem.customer.service;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.customer.client.AccountClient;
import feign.FeignException;
import com.bankingsystem.customer.dto.AccountDto;
import com.bankingsystem.customer.dto.ChequeBookRequestDto;
import com.bankingsystem.customer.dto.CreateChequeBookRequest;
import com.bankingsystem.customer.entity.ChequeBookRequest;
import com.bankingsystem.customer.entity.ChequeBookStatus;
import com.bankingsystem.customer.exception.AccountNotFoundException;
import com.bankingsystem.customer.exception.ForbiddenRequestException;
import com.bankingsystem.customer.exception.RequestAccountTypeException;
import com.bankingsystem.customer.exception.RequestInvalidException;
import com.bankingsystem.customer.exception.RequestLimitReachedException;
import com.bankingsystem.customer.exception.RequestNotFoundException;
import com.bankingsystem.customer.exception.RequestStateException;
import com.bankingsystem.customer.helper.CallerIdentity;
import com.bankingsystem.customer.helper.DecisionReason;
import com.bankingsystem.customer.helper.RequestLanguage;
import com.bankingsystem.customer.helper.ServiceRequestNotifications;
import com.bankingsystem.customer.repository.ChequeBookRequestRepository;

import lombok.RequiredArgsConstructor;

/**
 * Cheque book requests: the customer asks on one of their own current accounts, the bank approves
 * and then hands the book over, and the customer can follow every step or cancel while no book has
 * been issued yet. The bank's decision reaches the customer as a notification in the language the
 * request was filed in.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ChequeBookService {

    private static final Set<Integer> LEAVES_SOLD = Set.of(25, 50, 100);
    private static final List<ChequeBookStatus> OPEN_STATUSES =
            List.of(ChequeBookStatus.SUBMITTED, ChequeBookStatus.APPROVED);
    private static final int MOST_OPEN_REQUESTS = 3;
    private static final String CHEQUE_BOOK_ACCOUNT_TYPE = "CURRENT";
    private static final String NOTIFICATION_TYPE = "CHEQUE_BOOK";

    private final ChequeBookRequestRepository chequeBookRequestRepository;
    private final AccountClient accountClient;
    private final CustomerNotifier customerNotifier;

    public ChequeBookRequestDto submit(CreateChequeBookRequest request, String acceptLanguage) {
        Long customerId = CallerIdentity.requireCustomer();
        AccountDto account = accountOrThrow(request.getAccountId());
        if (!customerId.equals(account.getCustomerId())) {
            throw new ForbiddenRequestException("That account is not yours");
        }
        if (!account.isActive()) {
            throw new RequestStateException("A cheque book cannot be ordered on an inactive account");
        }
        if (!CHEQUE_BOOK_ACCOUNT_TYPE.equalsIgnoreCase(account.getAccountType())) {
            throw new RequestAccountTypeException("A cheque book is issued on a current account only");
        }
        if (!LEAVES_SOLD.contains(request.getLeaves())) {
            throw new RequestInvalidException("A cheque book has 25, 50 or 100 leaves");
        }
        if (chequeBookRequestRepository.countByAccountIdAndStatusIn(account.getId(), OPEN_STATUSES) > 0) {
            throw new RequestLimitReachedException("This account already has a cheque book request in progress");
        }
        if (chequeBookRequestRepository.countByCustomerIdAndStatusIn(customerId, OPEN_STATUSES)
                >= MOST_OPEN_REQUESTS) {
            throw new RequestLimitReachedException("You already have " + MOST_OPEN_REQUESTS
                    + " cheque book requests in progress. Wait for the bank to answer them first");
        }
        ChequeBookRequest saved = chequeBookRequestRepository.save(ChequeBookRequest.builder()
                .customerId(customerId)
                .accountId(account.getId())
                .accountNumber(account.getAccountNumber())
                .leaves(request.getLeaves())
                .status(ChequeBookStatus.SUBMITTED)
                .submittedAt(Instant.now())
                .language(RequestLanguage.of(acceptLanguage))
                .build());
        saved.setReference(RequestReference.format("CB", saved.getId()));
        return toDto(chequeBookRequestRepository.save(saved));
    }

    @Transactional(readOnly = true)
    public List<ChequeBookRequestDto> mine() {
        Long customerId = CallerIdentity.requireCustomer();
        return chequeBookRequestRepository.findByCustomerIdOrderBySubmittedAtDesc(customerId)
                .stream().map(this::toDto).toList();
    }

    /**
     * The customer can still walk away after the bank says yes: approving a request is a decision
     * on paper, and no book exists until it is issued. Only an issued, rejected or cancelled
     * request is past the point where cancelling means anything.
     */
    public ChequeBookRequestDto cancel(Long id) {
        ChequeBookRequest request = findOrThrow(id);
        CallerIdentity.requireOwnership(request.getCustomerId());
        if (!OPEN_STATUSES.contains(request.getStatus())) {
            throw new RequestStateException("Only a request the bank has not issued yet can be cancelled");
        }
        request.setStatus(ChequeBookStatus.CANCELLED);
        request.setDecidedAt(Instant.now());
        request.setDecisionReason(DecisionReason.CANCELLED_BY_CUSTOMER);
        return toDto(chequeBookRequestRepository.save(request));
    }

    public ChequeBookRequestDto approve(Long id) {
        CallerIdentity.requireBankWork();
        ChequeBookRequest request = findOrThrow(id);
        if (request.getStatus() != ChequeBookStatus.SUBMITTED) {
            throw new RequestStateException("Only a newly submitted request can be approved");
        }
        request.setStatus(ChequeBookStatus.APPROVED);
        request.setDecidedAt(Instant.now());
        ChequeBookRequest saved = chequeBookRequestRepository.save(request);
        customerNotifier.notifyCustomer(saved.getCustomerId(), NOTIFICATION_TYPE,
                ServiceRequestNotifications.chequeBookApproved(saved.getReference(), saved.getAccountNumber(),
                        saved.getLanguage()));
        return toDto(saved);
    }

    /**
     * Issuing the book is the end of the request, not a second decision: the approval time the
     * customer was told about stays exactly as it was.
     */
    public ChequeBookRequestDto issue(Long id) {
        CallerIdentity.requireBankWork();
        ChequeBookRequest request = findOrThrow(id);
        if (request.getStatus() != ChequeBookStatus.APPROVED) {
            throw new RequestStateException("Only an approved request can be issued");
        }
        request.setStatus(ChequeBookStatus.ISSUED);
        return toDto(chequeBookRequestRepository.save(request));
    }

    public ChequeBookRequestDto reject(Long id, String reason) {
        CallerIdentity.requireBankWork();
        ChequeBookRequest request = findOrThrow(id);
        if (request.getStatus() != ChequeBookStatus.SUBMITTED && request.getStatus() != ChequeBookStatus.APPROVED) {
            throw new RequestStateException("A request that is already finished cannot be rejected");
        }
        request.setStatus(ChequeBookStatus.REJECTED);
        request.setDecidedAt(Instant.now());
        request.setDecisionReason(reason == null || reason.isBlank() ? DecisionReason.REJECTED_BY_BANK : reason);
        ChequeBookRequest saved = chequeBookRequestRepository.save(request);
        customerNotifier.notifyCustomer(saved.getCustomerId(), NOTIFICATION_TYPE,
                ServiceRequestNotifications.chequeBookRejected(saved.getReference(), saved.getDecisionReason(),
                        saved.getLanguage()));
        return toDto(saved);
    }

    private ChequeBookRequest findOrThrow(Long id) {
        return chequeBookRequestRepository.findById(id)
                .orElseThrow(() -> new RequestNotFoundException("Cheque book request " + id + " not found"));
    }

    private AccountDto accountOrThrow(Long accountId) {
        ApiResponse<AccountDto> response;
        try {
            response = accountClient.getAccountById(accountId);
        } catch (FeignException.Forbidden forbidden) {
            throw new ForbiddenRequestException("That account is not yours");
        } catch (FeignException.NotFound missing) {
            throw new AccountNotFoundException("Account " + accountId + " not found");
        }
        if (response == null || response.getData() == null) {
            throw new AccountNotFoundException("Account " + accountId + " not found");
        }
        return response.getData();
    }

    private ChequeBookRequestDto toDto(ChequeBookRequest request) {
        return ChequeBookRequestDto.builder()
                .id(request.getId())
                .reference(request.getReference())
                .accountId(request.getAccountId())
                .accountNumber(request.getAccountNumber())
                .leaves(request.getLeaves())
                .status(request.getStatus())
                .submittedAt(request.getSubmittedAt())
                .decidedAt(request.getDecidedAt())
                .decisionReason(request.getDecisionReason())
                .build();
    }
}
