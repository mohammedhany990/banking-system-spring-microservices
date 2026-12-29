package com.bankingsystem.transaction.service;

import com.bankingsystem.contract.MoneyText;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.bankingsystem.contract.PageResponse;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.CreateNotificationDto;
import com.bankingsystem.transaction.dto.TellerDepositReversalRequest;
import com.bankingsystem.transaction.dto.TellerDepositRequest;
import com.bankingsystem.transaction.dto.TellerDepositView;
import com.bankingsystem.transaction.dto.TreasurySnapshot;
import com.bankingsystem.transaction.entity.DepositSource;
import com.bankingsystem.transaction.entity.LedgerEntry;
import com.bankingsystem.transaction.entity.LedgerEntryKind;
import com.bankingsystem.transaction.entity.LedgerLeg;
import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionDirection;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.entity.TransactionType;
import com.bankingsystem.transaction.entity.TreasuryAccount;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.exception.TransactionNotFoundException;
import com.bankingsystem.transaction.helper.BankMoney;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.LedgerEntryRepository;
import com.bankingsystem.transaction.repository.TransactionRepository;
import com.bankingsystem.transaction.helper.AccountMask;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class TellerDepositService {

    private static final List<TransactionType> TELLER_TYPES =
            List.of(TransactionType.DEPOSIT, TransactionType.DEPOSIT_REVERSAL);

    private final TransactionRepository transactionRepository;
    private final BankMoney bankMoney;
    private final TellerLedger tellerLedger;
    private final LedgerService ledgerService;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final NotificationClient notificationClient;

    public TellerDepositView deposit(TellerDepositRequest request, String idempotencyKey) {
        CallerIdentity.requireBankWork();
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new InvalidTransactionException("A teller deposit carries an Idempotency-Key");
        }
        if (request == null || request.getAccountId() == null || request.getAmount() == null
                || request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidTransactionException("An account and a positive amount are required");
        }
        if (request.getSource() == null) {
            throw new InvalidTransactionException("The money comes from cash, a cheque or a transfer, and the posting says which");
        }
        String reference = request.getReference() == null ? "" : request.getReference().trim();
        if (reference.isEmpty()) {
            throw new InvalidTransactionException("A deposit carries the reference of the money it brings in");
        }

        com.bankingsystem.transaction.dto.AccountDto account = asBank(() -> bankMoney.account(request.getAccountId()));
        Transaction already = transactionRepository
                .findByCustomerIdAndIdempotencyKey(account.getCustomerId(), idempotencyKey).orElse(null);
        if (already != null) {
            return viewOf(already, account.getAccountNumber(), null, null,
                    "This request key has already been posted");
        }

        com.bankingsystem.transaction.dto.CustomerDto customer = asBank(() -> bankMoney.customer(account.getCustomerId()));
        String operator = CallerIdentity.username();
        boolean ownNarration = request.getNarration() != null && !request.getNarration().isBlank();
        String narration = ownNarration
                ? request.getNarration().trim()
                : "Deposit of " + MoneyText.amount(request.getAmount()) + " EGP in " + label(request.getSource());

        Transaction reserved;
        try {
            reserved = tellerLedger.reserve(Transaction.builder()
                    .accountId(account.getId())
                    .customerId(account.getCustomerId())
                    .amount(request.getAmount())
                    .type(TransactionType.DEPOSIT)
                    .direction(TransactionDirection.IN)
                    .description(narration)
                    // The bank's own sentence is written from these on screen and on the printed
                    // statement; a teller's own words are his, and are printed as he wrote them.
                    .descriptionCode(ownNarration ? null
                            : "teller_deposit_" + request.getSource().name().toLowerCase(java.util.Locale.ROOT))
                    .descriptionParam(ownNarration ? null : MoneyText.amount(request.getAmount()))
                    .transactionDate(LocalDateTime.now())
                    .referenceNumber(newReference())
                    .idempotencyKey(idempotencyKey)
                    .depositSource(request.getSource())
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

        com.bankingsystem.transaction.dto.AccountDto updated;
        try {
            updated = asBank(() -> bankMoney.credit(account.getId(), request.getAmount()));
        } catch (RuntimeException creditFailure) {
            tellerLedger.refuse(reserved.getId());
            throw creditFailure;
        }

        LedgerEntry entry;
        try {
            entry = tellerLedger.complete(reserved.getId(), LedgerEntryKind.TELLER_DEPOSIT, operator, null,
                    LedgerLeg.treasury(TreasuryAccount.forDepositSource(request.getSource()), request.getAmount()),
                    LedgerLeg.customer(account.getId(), request.getAmount()), null);
        } catch (RuntimeException postingFailure) {
            try {
                asBank(() -> bankMoney.debit(account.getId(), request.getAmount()));
            } catch (RuntimeException compensationFailure) {
                log.error("The deposit {} was credited to account {} and could not be posted back",
                        reserved.getId(), account.getId(), compensationFailure);
            }
            tellerLedger.refuse(reserved.getId());
            throw postingFailure;
        }

        notify(customer, "DEPOSIT", "Deposit received",
                "Dear " + customer.getFirstName() + ", " + MoneyText.amount(request.getAmount()) + " EGP was paid into account "
                        + mask(account.getAccountNumber()) + " in " + label(request.getSource())
                        + ", reference " + reference + ".",
                java.util.Map.of("amount", MoneyText.amount(request.getAmount()),
                        "account", mask(account.getAccountNumber())));

        Transaction posted = transactionRepository.findById(reserved.getId()).orElse(reserved);
        return viewOf(posted, account.getAccountNumber(), updated.getBalance(), entry, "Deposit posted");
    }

    public TellerDepositView reverse(Long transactionId, TellerDepositReversalRequest request) {
        CallerIdentity.requireBankWork();
        String reason = request == null || request.getReason() == null ? "" : request.getReason().trim();
        if (reason.isEmpty()) {
            throw new InvalidTransactionException("A reversal needs a reason the customer is told");
        }
        Transaction original = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new TransactionNotFoundException("No transaction has id " + transactionId));
        if (original.getType() != TransactionType.DEPOSIT || original.getDepositSource() == null) {
            throw new InvalidTransactionException("Only a teller deposit is reversed here");
        }
        if (transactionRepository.existsByReversalOfId(transactionId)) {
            throw new InvalidTransactionException("That deposit has already been reversed");
        }
        if (original.getStatus() != TransactionStatus.COMPLETED) {
            throw new InvalidTransactionException("That deposit is not posted, so there is nothing to reverse");
        }

        com.bankingsystem.transaction.dto.AccountDto account = asBank(() -> bankMoney.account(original.getAccountId()));
        com.bankingsystem.transaction.dto.CustomerDto customer = asBank(() -> bankMoney.customer(original.getCustomerId()));
        String operator = CallerIdentity.username();

        Transaction reserved;
        try {
            reserved = tellerLedger.reserve(Transaction.builder()
                    .accountId(original.getAccountId())
                    .customerId(original.getCustomerId())
                    .amount(original.getAmount())
                    .type(TransactionType.DEPOSIT_REVERSAL)
                    .direction(TransactionDirection.OUT)
                    .description("Reversal of " + original.getReferenceNumber())
                    .descriptionCode("teller_reversal")
                    .descriptionParam(original.getReferenceNumber())
                    .transactionDate(LocalDateTime.now())
                    .referenceNumber(newReference())
                    .idempotencyKey("reversal-of-" + transactionId)
                    .depositSource(original.getDepositSource())
                    .sourceReference(original.getSourceReference())
                    .operatorUsername(operator)
                    .reversalOfId(transactionId)
                    .reversalReason(reason)
                    .build());
        } catch (DataIntegrityViolationException raced) {
            throw new InvalidTransactionException("That deposit has already been reversed");
        }

        com.bankingsystem.transaction.dto.AccountDto updated;
        try {
            updated = asBank(() -> bankMoney.debit(account.getId(), original.getAmount()));
        } catch (RuntimeException debitFailure) {
            tellerLedger.refuse(reserved.getId());
            throw debitFailure;
        }

        LedgerEntry entry;
        try {
            entry = tellerLedger.complete(reserved.getId(), LedgerEntryKind.TELLER_DEPOSIT_REVERSAL, operator,
                    reason,
                    LedgerLeg.customer(account.getId(), original.getAmount()),
                    LedgerLeg.treasury(TreasuryAccount.forDepositSource(original.getDepositSource()),
                            original.getAmount()),
                    transactionId);
        } catch (RuntimeException postingFailure) {
            try {
                asBank(() -> bankMoney.credit(account.getId(), original.getAmount()));
            } catch (RuntimeException compensationFailure) {
                log.error("The reversal {} was debited from account {} and could not be posted back",
                        reserved.getId(), account.getId(), compensationFailure);
            }
            tellerLedger.refuse(reserved.getId());
            throw postingFailure;
        }

        notify(customer, "DEPOSIT_REVERSED", "Deposit reversed",
                "Dear " + customer.getFirstName() + ", the deposit of " + MoneyText.amount(original.getAmount())
                        + " EGP on account " + mask(account.getAccountNumber()) + " was reversed. Reason: " + reason + ".",
                java.util.Map.of("amount", MoneyText.amount(original.getAmount()),
                        "account", mask(account.getAccountNumber()),
                        "reason", reason));

        Transaction posted = transactionRepository.findById(reserved.getId()).orElse(reserved);
        return viewOf(posted, account.getAccountNumber(), updated.getBalance(), entry, "Reversal posted");
    }

    public PageResponse<TellerDepositView> deposits(Long accountId, int page, int size) {
        CallerIdentity.requireBankWork();
        PageRequest request = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Page<Transaction> found = accountId == null
                ? transactionRepository.findByTypeInOrderByIdDesc(TELLER_TYPES, request)
                : transactionRepository.findByAccountIdAndTypeInOrderByIdDesc(accountId, TELLER_TYPES, request);
        String accountNumber = accountId == null ? null : asBank(() -> bankMoney.account(accountId).getAccountNumber());
        List<TellerDepositView> rows = found.getContent().stream()
                .map(row -> viewOf(row, accountNumber, null, null, null))
                .toList();
        return new PageResponse<>(rows, found.getNumber(), found.getSize(), found.getTotalElements(),
                found.getTotalPages());
    }

    public TreasurySnapshot treasury() {
        CallerIdentity.requireBankWork();
        return new TreasurySnapshot(ledgerService.treasuryPositions(), ledgerService.customerLiability());
    }

    private TellerDepositView viewOf(Transaction row, String accountNumber, BigDecimal balanceAfter,
            LedgerEntry entry, String message) {
        LedgerEntry resolved = entry;
        if (resolved == null && row.getLedgerEntryId() != null) {
            resolved = ledgerEntryRepository.findById(row.getLedgerEntryId()).orElse(null);
        }
        return TellerDepositView.builder()
                .transactionId(String.valueOf(row.getId()))
                .accountId(row.getAccountId())
                .accountNumber(accountNumber == null ? null : mask(accountNumber))
                .customerId(row.getCustomerId())
                .amount(row.getAmount())
                .source(row.getDepositSource() == null ? null : row.getDepositSource().name())
                .reference(row.getSourceReference())
                .narration(row.getDescription())
                .operator(row.getOperatorUsername())
                .status(row.getStatus() == null ? null : row.getStatus().name())
                .postedAt(row.getTransactionDate())
                .entryNumber(resolved == null ? null : resolved.getEntryNumber())
                .balanceAfter(balanceAfter)
                .reversalOf(row.getReversalOfId() == null ? null : String.valueOf(row.getReversalOfId()))
                .reversalReason(row.getReversalReason())
                .message(message)
                .build();
    }

    private void notify(com.bankingsystem.transaction.dto.CustomerDto customer, String title, String message) {
        notify(customer, "TRANSACTION", title, message, java.util.Map.of());
    }

    private void notify(com.bankingsystem.transaction.dto.CustomerDto customer, String type, String title,
            String message, java.util.Map<String, String> facts) {
        try {
            notificationClient.createNotification(CreateNotificationDto.builder()
                    .customerId(customer.getId())
                    .customerEmail(customer.getEmail())
                    .title(title)
                    .type(type)
                    .message(message)
                    .params(facts)
                    .build());
        } catch (Exception e) {
            log.error("Failed to send a deposit notification to customer {}", customer.getId(), e);
        }
    }

    private String label(DepositSource source) {
        return switch (source) {
            case CASH -> "cash at the branch";
            case CHEQUE -> "a cheque";
            case INCOMING_TRANSFER -> "an incoming transfer";
        };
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
