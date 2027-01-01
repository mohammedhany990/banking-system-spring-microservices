package com.bankingsystem.transaction.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.bankingsystem.contract.MoneyText;
import com.bankingsystem.contract.PageResponse;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.CreateNotificationDto;
import com.bankingsystem.transaction.dto.CustomerDto;
import com.bankingsystem.transaction.dto.TellerWithdrawalRequest;
import com.bankingsystem.transaction.dto.TellerWithdrawalView;
import com.bankingsystem.transaction.entity.LedgerEntry;
import com.bankingsystem.transaction.entity.LedgerEntryKind;
import com.bankingsystem.transaction.entity.LedgerLeg;
import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionDirection;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.entity.TransactionType;
import com.bankingsystem.transaction.entity.TreasuryAccount;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.helper.AccountMask;
import com.bankingsystem.transaction.helper.BankMoney;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.LedgerEntryRepository;
import com.bankingsystem.transaction.repository.TransactionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class TellerWithdrawalService {

    private final TransactionRepository transactionRepository;
    private final BankMoney bankMoney;
    private final TellerLedger tellerLedger;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final NotificationClient notificationClient;

    public TellerWithdrawalView withdraw(TellerWithdrawalRequest request, String idempotencyKey) {
        CallerIdentity.requireBankWork();
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new InvalidTransactionException("A teller withdrawal carries an Idempotency-Key");
        }
        if (request == null || request.getAccountId() == null || request.getAmount() == null
                || request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidTransactionException("An account and a positive amount are required");
        }
        String reference = request.getReference() == null ? "" : request.getReference().trim();
        if (reference.isEmpty()) {
            throw new InvalidTransactionException("A teller withdrawal carries its branch reference");
        }

        AccountDto account = asBank(() -> bankMoney.account(request.getAccountId()));
        if (!account.isActive()) {
            throw new InvalidTransactionException("Cannot withdraw from an inactive account");
        }
        Transaction already = transactionRepository
                .findByCustomerIdAndIdempotencyKey(account.getCustomerId(), idempotencyKey).orElse(null);
        if (already != null) {
            return viewOf(already, account.getAccountNumber(), null, null,
                    "This request key has already been posted");
        }

        CustomerDto customer = asBank(() -> bankMoney.customer(account.getCustomerId()));
        String operator = CallerIdentity.username();
        String narration = request.getNarration() == null ? "" : request.getNarration().trim();
        boolean ownNarration = !narration.isEmpty();
        Transaction reserved;
        try {
            reserved = tellerLedger.reserve(Transaction.builder()
                    .accountId(account.getId())
                    .customerId(account.getCustomerId())
                    .amount(request.getAmount())
                    .type(TransactionType.WITHDRAWAL)
                    .direction(TransactionDirection.OUT)
                    .description(ownNarration ? narration : "Cash withdrawal at the branch")
                    .descriptionCode(ownNarration ? null : "teller_withdrawal")
                    .descriptionParam(ownNarration ? null : MoneyText.amount(request.getAmount()))
                    .transactionDate(LocalDateTime.now())
                    .referenceNumber(newReference())
                    .idempotencyKey(idempotencyKey)
                    .sourceReference(reference)
                    .operatorUsername(operator)
                    .build());
        } catch (DataIntegrityViolationException raced) {
            Transaction winner = transactionRepository
                    .findByCustomerIdAndIdempotencyKey(account.getCustomerId(), idempotencyKey).orElse(null);
            if (winner != null) {
                return viewOf(winner, account.getAccountNumber(), null, null,
                        "This request key has already been posted");
            }
            throw raced;
        }

        AccountDto updated;
        try {
            updated = asBank(() -> bankMoney.debit(account.getId(), request.getAmount()));
        } catch (RuntimeException debitFailure) {
            tellerLedger.refuse(reserved.getId());
            throw debitFailure;
        }

        LedgerEntry entry;
        try {
            entry = tellerLedger.complete(reserved.getId(), LedgerEntryKind.WITHDRAWAL, operator, null,
                    LedgerLeg.customer(account.getId(), request.getAmount()),
                    LedgerLeg.treasury(TreasuryAccount.CASH_AT_BRANCH, request.getAmount()), null);
        } catch (RuntimeException postingFailure) {
            try {
                asBank(() -> bankMoney.credit(account.getId(), request.getAmount()));
            } catch (RuntimeException compensationFailure) {
                log.error("The teller withdrawal {} was debited from account {} and could not be posted back",
                        reserved.getId(), account.getId(), compensationFailure);
            }
            tellerLedger.refuse(reserved.getId());
            throw postingFailure;
        }

        notify(customer, request.getAmount(), account.getAccountNumber(), reference);
        Transaction posted = transactionRepository.findById(reserved.getId()).orElse(reserved);
        return viewOf(posted, account.getAccountNumber(), updated.getBalance(), entry, "Withdrawal posted");
    }

    public PageResponse<TellerWithdrawalView> withdrawals(Long accountId, int page, int size) {
        CallerIdentity.requireBankWork();
        PageRequest request = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        List<TransactionType> types = List.of(TransactionType.WITHDRAWAL);
        Page<Transaction> found = accountId == null
                ? transactionRepository.findByTypeInOrderByIdDesc(types, request)
                : transactionRepository.findByAccountIdAndTypeInOrderByIdDesc(accountId, types, request);
        String accountNumber = accountId == null ? null : asBank(() -> bankMoney.account(accountId).getAccountNumber());
        List<TellerWithdrawalView> rows = found.getContent().stream()
                .map(row -> viewOf(row, accountNumber, null, null, null))
                .toList();
        return new PageResponse<>(rows, found.getNumber(), found.getSize(), found.getTotalElements(),
                found.getTotalPages());
    }

    private TellerWithdrawalView viewOf(Transaction row, String accountNumber, BigDecimal balanceAfter,
            LedgerEntry entry, String message) {
        LedgerEntry resolved = entry;
        if (resolved == null && row.getLedgerEntryId() != null) {
            resolved = ledgerEntryRepository.findById(row.getLedgerEntryId()).orElse(null);
        }
        return TellerWithdrawalView.builder()
                .transactionId(String.valueOf(row.getId()))
                .accountId(row.getAccountId())
                .accountNumber(accountNumber == null ? null : mask(accountNumber))
                .customerId(row.getCustomerId())
                .amount(row.getAmount())
                .reference(row.getSourceReference())
                .narration(row.getDescription())
                .operator(row.getOperatorUsername())
                .status(row.getStatus() == null ? null : row.getStatus().name())
                .postedAt(row.getTransactionDate())
                .entryNumber(resolved == null ? null : resolved.getEntryNumber())
                .balanceAfter(balanceAfter)
                .message(message)
                .build();
    }

    private void notify(CustomerDto customer, BigDecimal amount, String accountNumber, String reference) {
        try {
            notificationClient.createNotification(CreateNotificationDto.builder()
                    .customerId(customer.getId())
                    .customerEmail(customer.getEmail())
                    .title("Withdrawal Successful")
                    .type("WITHDRAWAL")
                    .message("Dear " + customer.getFirstName() + ", " + MoneyText.amount(amount)
                            + " EGP was withdrawn from account " + mask(accountNumber)
                            + " at the branch, reference " + reference + ".")
                    .params(Map.of("amount", MoneyText.amount(amount), "account", mask(accountNumber)))
                    .build());
        } catch (Exception e) {
            log.error("Failed to send a withdrawal notification to customer {}", customer.getId(), e);
        }
    }

    private String newReference() {
        return "TXN-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    private String mask(String accountNumber) {
        if (accountNumber == null || accountNumber.length() <= 4) {
            return accountNumber;
        }
        return AccountMask.of(accountNumber);
    }

    private <T> T asBank(java.util.function.Supplier<T> work) {
        com.bankingsystem.security.AuthenticatedCaller person = com.bankingsystem.security.CallerContext.current();
        com.bankingsystem.security.CallerContext.set(new com.bankingsystem.security.AuthenticatedCaller(
                "service", null, null, com.bankingsystem.security.InternalCall.ROLE));
        try {
            return work.get();
        } finally {
            if (person == null) {
                com.bankingsystem.security.CallerContext.clear();
            } else {
                com.bankingsystem.security.CallerContext.set(person);
            }
        }
    }
}
