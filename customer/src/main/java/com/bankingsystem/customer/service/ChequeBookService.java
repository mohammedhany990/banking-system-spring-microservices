package com.bankingsystem.customer.service;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.customer.client.AccountClient;
import com.bankingsystem.customer.dto.AccountDto;
import com.bankingsystem.customer.dto.ChequeBookRequestDto;
import com.bankingsystem.customer.dto.CreateChequeBookRequest;
import com.bankingsystem.customer.entity.ChequeBookRequest;
import com.bankingsystem.customer.entity.ChequeBookStatus;
import com.bankingsystem.customer.exception.AccountNotFoundException;
import com.bankingsystem.customer.exception.ForbiddenRequestException;
import com.bankingsystem.customer.exception.RequestInvalidException;
import com.bankingsystem.customer.exception.RequestNotFoundException;
import com.bankingsystem.customer.exception.RequestStateException;
import com.bankingsystem.customer.helper.CallerIdentity;
import com.bankingsystem.customer.helper.DecisionReason;
import com.bankingsystem.customer.repository.ChequeBookRequestRepository;

import lombok.RequiredArgsConstructor;

/**
 * Cheque book requests: the customer asks on one of their own accounts, the bank approves and then
 * hands the book over, and the customer can follow every step or cancel while it is still new.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ChequeBookService {

    private static final Set<Integer> LEAVES_SOLD = Set.of(25, 50, 100);

    private final ChequeBookRequestRepository chequeBookRequestRepository;
    private final AccountClient accountClient;

    public ChequeBookRequestDto submit(CreateChequeBookRequest request) {
        Long customerId = CallerIdentity.requireCustomer();
        AccountDto account = accountOrThrow(request.getAccountId());
        if (!customerId.equals(account.getCustomerId())) {
            throw new ForbiddenRequestException("That account is not yours");
        }
        if (!account.isActive()) {
            throw new RequestStateException("A cheque book cannot be ordered on an inactive account");
        }
        if (!LEAVES_SOLD.contains(request.getLeaves())) {
            throw new RequestInvalidException("A cheque book has 25, 50 or 100 leaves");
        }
        ChequeBookRequest saved = chequeBookRequestRepository.save(ChequeBookRequest.builder()
                .customerId(customerId)
                .accountId(account.getId())
                .accountNumber(account.getAccountNumber())
                .leaves(request.getLeaves())
                .status(ChequeBookStatus.SUBMITTED)
                .submittedAt(Instant.now())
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

    public ChequeBookRequestDto cancel(Long id) {
        ChequeBookRequest request = findOrThrow(id);
        CallerIdentity.requireOwnership(request.getCustomerId());
        if (request.getStatus() != ChequeBookStatus.SUBMITTED) {
            throw new RequestStateException("Only a request the bank has not decided yet can be cancelled");
        }
        request.setStatus(ChequeBookStatus.CANCELLED);
        request.setDecidedAt(Instant.now());
        request.setDecisionReason(DecisionReason.CANCELLED_BY_CUSTOMER);
        return toDto(chequeBookRequestRepository.save(request));
    }

    public ChequeBookRequestDto approve(Long id) {
        CallerIdentity.requireAdmin();
        ChequeBookRequest request = findOrThrow(id);
        if (request.getStatus() != ChequeBookStatus.SUBMITTED) {
            throw new RequestStateException("Only a newly submitted request can be approved");
        }
        request.setStatus(ChequeBookStatus.APPROVED);
        request.setDecidedAt(Instant.now());
        return toDto(chequeBookRequestRepository.save(request));
    }

    public ChequeBookRequestDto issue(Long id) {
        CallerIdentity.requireAdmin();
        ChequeBookRequest request = findOrThrow(id);
        if (request.getStatus() != ChequeBookStatus.APPROVED) {
            throw new RequestStateException("Only an approved request can be issued");
        }
        request.setStatus(ChequeBookStatus.ISSUED);
        request.setDecidedAt(Instant.now());
        return toDto(chequeBookRequestRepository.save(request));
    }

    public ChequeBookRequestDto reject(Long id, String reason) {
        CallerIdentity.requireAdmin();
        ChequeBookRequest request = findOrThrow(id);
        if (request.getStatus() != ChequeBookStatus.SUBMITTED && request.getStatus() != ChequeBookStatus.APPROVED) {
            throw new RequestStateException("A request that is already finished cannot be rejected");
        }
        request.setStatus(ChequeBookStatus.REJECTED);
        request.setDecidedAt(Instant.now());
        request.setDecisionReason(reason == null || reason.isBlank() ? DecisionReason.REJECTED_BY_BANK : reason);
        return toDto(chequeBookRequestRepository.save(request));
    }

    private ChequeBookRequest findOrThrow(Long id) {
        return chequeBookRequestRepository.findById(id)
                .orElseThrow(() -> new RequestNotFoundException("Cheque book request " + id + " not found"));
    }

    private AccountDto accountOrThrow(Long accountId) {
        ApiResponse<AccountDto> response = accountClient.getAccountById(accountId);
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
