package com.bankingsystem.transaction.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.bankingsystem.contract.PageResponse;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.TransferHistoryRow;
import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionType;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.TransactionRepository;
import com.bankingsystem.transaction.helper.AccountMask;

import lombok.RequiredArgsConstructor;

/**
 * The customer's transfers, both the ones they sent and the ones they received, with where each
 * one stands. Account numbers are masked, the same way the rest of the API shows them.
 */
@Service
@RequiredArgsConstructor
public class TransferHistoryService {

    private final TransactionRepository transactionRepository;
    private final CustomerAccounts customerAccounts;

    public PageResponse<TransferHistoryRow> page(int page, int size) {
        Long customerId = CallerIdentity.requireCustomerId();
        List<AccountDto> accounts = customerAccounts.of(customerId);
        int requestedSize = Math.min(Math.max(size, 1), 100);
        if (accounts.isEmpty()) {
            return new PageResponse<>(List.of(), page, requestedSize, 0, 0);
        }
        Map<Long, String> numbersById = accounts.stream()
                .collect(Collectors.toMap(AccountDto::getId, AccountDto::getAccountNumber));
        PageRequest pageable = PageRequest.of(page, requestedSize,
                Sort.by(Sort.Direction.DESC, "transactionDate"));
        Page<Transaction> found = transactionRepository.findByAccountIdInAndType(
                List.copyOf(numbersById.keySet()), TransactionType.TRANSFER, pageable);
        List<TransferHistoryRow> rows = found.getContent().stream()
                .map(transaction -> new TransferHistoryRow(
                        transaction.getId(),
                        transaction.getReferenceNumber(),
                        transaction.getDirection() == null ? null : transaction.getDirection().name(),
                        transaction.getAmount(),
                        transaction.getStatus().name(),
                        transaction.getTransactionDate(),
                        masked(numbersById.get(transaction.getAccountId())),
                        masked(transaction.getCounterpartyAccountNumber()),
                        transaction.getDescription()))
                .toList();
        return new PageResponse<>(rows, found.getNumber(), found.getSize(),
                found.getTotalElements(), found.getTotalPages());
    }

    private String masked(String accountNumber) {
        return accountNumber == null ? null : AccountMask.of(accountNumber);
    }
}
