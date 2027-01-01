package com.bankingsystem.transaction.service;

import com.bankingsystem.contract.MoneyText;
import com.bankingsystem.transaction.client.AccountClient;
import com.bankingsystem.transaction.client.CustomerClient;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.*;
import com.bankingsystem.transaction.entity.LedgerEntryKind;
import com.bankingsystem.transaction.entity.LedgerLeg;
import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.ScheduledTransfer;
import com.bankingsystem.transaction.entity.TreasuryAccount;
import com.bankingsystem.transaction.entity.TransactionDirection;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.entity.TransactionType;
import com.bankingsystem.transaction.exception.ForbiddenOperationException;
import com.bankingsystem.transaction.exception.InsufficientBalanceException;
import com.bankingsystem.transaction.exception.AccountNotFoundException;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.exception.TransferException;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.PageResponse;
import com.bankingsystem.transaction.statement.StatementLanguage;
import com.bankingsystem.transaction.statement.StatementPdfService;
import com.bankingsystem.transaction.helper.AccountStatementBuilder;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.TransactionRepository;
import com.bankingsystem.transaction.helper.AccountMask;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import jakarta.persistence.criteria.Predicate;

import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TransactionService {

    private static final int MAX_STATEMENT_ROWS = 5000;

    private final TransactionRepository transactionRepository;
    private final AccountClient accountClient;
    private final CustomerClient customerClient;
    private final NotificationClient notificationClient;
    private final TransferLimitService transferLimitService;
    private final TransferConfirmationService transferConfirmationService;
    private final StatementPdfService statementPdfService;
    private final LedgerService ledgerService;
    private final com.bankingsystem.security.InternalCallToken internalCallToken;
    private final TransactionReservation transactionReservation;

    /** Above this, a transfer needs the code whether the customer asked for one or not. */
    @org.springframework.beans.factory.annotation.Value("${banking.transfers.confirmation-threshold:25000}")
    private java.math.BigDecimal confirmationCeiling;

    public TransactionResponse withdraw(WithdrawRequest request, String idempotencyKey) {
        validate(request == null ? null : request.getAccountId(), request == null ? null : request.getAmount());

        AccountDto account = getAccountOrThrow(request.getAccountId());
        CallerIdentity.requireOwnership(account.getCustomerId());
        Transaction duplicate = findDuplicate(account.getCustomerId(), idempotencyKey);
        if (duplicate != null) {
            return duplicateResponse(duplicate);
        }
        if (!account.isActive()) {
            throw new InvalidTransactionException("Cannot withdraw from an inactive account");
        }
        CustomerDto customer = getCustomerOrThrow(account.getCustomerId());

        Transaction transaction = Transaction.builder()
                .accountId(account.getId())
                .customerId(account.getCustomerId())
                .amount(request.getAmount())
                .type(TransactionType.WITHDRAWAL)
                .direction(TransactionDirection.OUT)
                .status(TransactionStatus.PENDING)
                .description(request.getDescription())
                .transactionDate(LocalDateTime.now())
                .referenceNumber(newReference())
                .idempotencyKey(idempotencyKey)
                .build();
        try {
            transaction = transactionReservation.reserve(transaction);
        } catch (DataIntegrityViolationException raced) {
            Transaction winner = findDuplicate(account.getCustomerId(), idempotencyKey);
            if (winner != null) {
                return duplicateResponse(winner);
            }
            throw raced;
        }

        AccountDto updated;
        try {
            updated = debitAccount(account.getId(), request.getAmount());
        } catch (RuntimeException debitFailure) {
            markRejected(transaction);
            throw debitFailure;
        }
        transaction.setStatus(TransactionStatus.COMPLETED);
        transactionRepository.save(transaction);

        postLedger(LedgerEntryKind.WITHDRAWAL, transaction,
                LedgerLeg.customer(account.getId(), request.getAmount()),
                LedgerLeg.treasury(TreasuryAccount.CASH_AT_BRANCH, request.getAmount()));

        notify(customer, "WITHDRAWAL", "Withdrawal Successful",
                "Dear " + customer.getFirstName() + ", your withdrawal of "
                        + MoneyText.amount(request.getAmount()) + " EGP was successful.",
                java.util.Map.of("amount", MoneyText.amount(request.getAmount()),
                        "account", mask(account.getAccountNumber())));

        return buildResponse(transaction, updated.getBalance(), account.getAccountNumber(), customer,
                "Withdrawal successful");
    }

    public TransactionResponse disburseLoan(LoanMoneyRequest request, String idempotencyKey) {
        validate(request == null ? null : request.getAccountId(), request == null ? null : request.getAmount());
        CallerIdentity.requireBankWork();

        AccountDto account = getAccountOrThrow(request.getAccountId());
        CallerIdentity.requireOwnership(account.getCustomerId());
        Transaction duplicate = findDuplicate(account.getCustomerId(), idempotencyKey);
        if (duplicate != null) {
            return duplicateResponse(duplicate);
        }
        if (!account.isActive()) {
            throw new InvalidTransactionException("Cannot pay a loan out into an inactive account");
        }
        CustomerDto customer = getCustomerOrThrow(account.getCustomerId());

        Transaction transaction = Transaction.builder()
                .accountId(account.getId())
                .customerId(account.getCustomerId())
                .amount(request.getAmount())
                .type(TransactionType.LOAN_DISBURSEMENT)
                .direction(TransactionDirection.IN)
                .status(TransactionStatus.PENDING)
                .description(describe(request, "Loan payout"))
                .descriptionCode(request.getLoanId() == null ? null : "loan_payout")
                .descriptionParam(request.getLoanId() == null ? null : String.valueOf(request.getLoanId()))
                .transactionDate(LocalDateTime.now())
                .referenceNumber(newReference())
                .idempotencyKey(idempotencyKey)
                .build();
        try {
            transaction = transactionReservation.reserve(transaction);
        } catch (DataIntegrityViolationException raced) {
            Transaction winner = findDuplicate(account.getCustomerId(), idempotencyKey);
            if (winner != null) {
                return duplicateResponse(winner);
            }
            throw raced;
        }

        AccountDto updated;
        try {
            updated = creditAccount(account.getId(), request.getAmount());
        } catch (RuntimeException creditFailure) {
            markRejected(transaction);
            throw creditFailure;
        }
        transaction.setStatus(TransactionStatus.COMPLETED);
        transactionRepository.save(transaction);

        postLedger(LedgerEntryKind.LOAN_DISBURSEMENT, transaction,
                LedgerLeg.treasury(TreasuryAccount.LOANS_RECEIVABLE, request.getAmount()),
                LedgerLeg.customer(account.getId(), request.getAmount()));

        notify(customer, "LOAN_PAYOUT", "Loan paid out",
                "Dear " + customer.getFirstName() + ", your loan of "
                        + MoneyText.amount(request.getAmount()) + " EGP was paid into account "
                        + mask(account.getAccountNumber()) + ".",
                java.util.Map.of("amount", MoneyText.amount(request.getAmount()),
                        "account", mask(account.getAccountNumber())));

        return buildResponse(transaction, updated.getBalance(), account.getAccountNumber(), customer,
                "Loan paid out");
    }

    public TransactionResponse collectLoanRepayment(LoanMoneyRequest request, String idempotencyKey) {
        validate(request == null ? null : request.getAccountId(), request == null ? null : request.getAmount());

        AccountDto account = getAccountOrThrow(request.getAccountId());
        CallerIdentity.requireOwnership(account.getCustomerId());
        Transaction duplicate = findDuplicate(account.getCustomerId(), idempotencyKey);
        if (duplicate != null) {
            return duplicateResponse(duplicate);
        }
        if (!account.isActive()) {
            throw new InvalidTransactionException("Cannot take a repayment from an inactive account");
        }
        CustomerDto customer = getCustomerOrThrow(account.getCustomerId());

        Transaction transaction = Transaction.builder()
                .accountId(account.getId())
                .customerId(account.getCustomerId())
                .amount(request.getAmount())
                .type(TransactionType.LOAN_REPAYMENT)
                .direction(TransactionDirection.OUT)
                .status(TransactionStatus.PENDING)
                .description(describe(request, "Loan repayment"))
                .descriptionCode(request.getLoanId() == null ? null : "loan_installment")
                .descriptionParam(request.getLoanId() == null ? null : String.valueOf(request.getLoanId()))
                .descriptionParam2(request.getInstallment() == null ? null : String.valueOf(request.getInstallment()))
                .transactionDate(LocalDateTime.now())
                .referenceNumber(newReference())
                .idempotencyKey(idempotencyKey)
                .build();
        try {
            transaction = transactionReservation.reserve(transaction);
        } catch (DataIntegrityViolationException raced) {
            Transaction winner = findDuplicate(account.getCustomerId(), idempotencyKey);
            if (winner != null) {
                return duplicateResponse(winner);
            }
            throw raced;
        }

        AccountDto updated;
        try {
            updated = debitAccount(account.getId(), request.getAmount());
        } catch (RuntimeException debitFailure) {
            markRejected(transaction);
            throw debitFailure;
        }
        transaction.setStatus(TransactionStatus.COMPLETED);
        transactionRepository.save(transaction);

        postLedger(LedgerEntryKind.LOAN_REPAYMENT, transaction,
                LedgerLeg.customer(account.getId(), request.getAmount()),
                LedgerLeg.treasury(TreasuryAccount.LOANS_RECEIVABLE, request.getAmount()));

        notify(customer, "LOAN_REPAYMENT", "Loan repayment received",
                "Dear " + customer.getFirstName() + ", your repayment of "
                        + MoneyText.amount(request.getAmount()) + " EGP on account "
                        + mask(account.getAccountNumber()) + " was received.",
                java.util.Map.of("amount", MoneyText.amount(request.getAmount()),
                        "account", mask(account.getAccountNumber())));

        return buildResponse(transaction, updated.getBalance(), account.getAccountNumber(), customer,
                "Loan repayment received");
    }

    private String describe(LoanMoneyRequest request, String fallback) {
        return request.getDescription() == null || request.getDescription().isBlank()
                ? fallback
                : request.getDescription();
    }

    public TransactionResponse transfer(TransferRequest request, String idempotencyKey,
            String confirmationId, String transferCode) {
        if (request == null || request.getFromAccountId() == null || request.getToAccountId() == null
                || request.getAmount() == null || request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidTransactionException("Invalid transfer request");
        }
        if (request.getFromAccountId().equals(request.getToAccountId())) {
            throw new InvalidTransactionException("Cannot transfer to the same account");
        }

        AccountDto sender = getAccountOrThrow(request.getFromAccountId());
        CallerIdentity.requireOwnership(sender.getCustomerId());
        Transaction duplicate = findDuplicate(sender.getCustomerId(), idempotencyKey);
        if (duplicate != null) {
            return duplicateResponse(duplicate);
        }
        AccountDto receiver = getAccountOrThrow(request.getToAccountId());
        requireTransferCode(sender, receiver, request.getAmount(), confirmationId, transferCode);
        return transferInternal(sender, receiver, request.getAmount(),
                request.getDescription(), idempotencyKey);
    }

    /**
     * A transfer to an account number: a saved payee or someone else's account. The number is
     * resolved by the account service, which is the only place that knows what an account
     * number means, and the same atomic move is used as for a transfer between own accounts.
     */
    public TransactionResponse transferToAccount(TransferToAccountRequest request, String idempotencyKey,
            String confirmationId, String transferCode) {
        if (request == null || request.getFromAccountId() == null || request.getAmount() == null
                || request.getAmount().compareTo(BigDecimal.ZERO) <= 0
                || request.getToAccountNumber() == null || request.getToAccountNumber().isBlank()) {
            throw new InvalidTransactionException("A source account, a destination account number and a positive amount are required");
        }
        AccountDto sender = getAccountOrThrow(request.getFromAccountId());
        CallerIdentity.requireOwnership(sender.getCustomerId());
        Transaction duplicate = findDuplicate(sender.getCustomerId(), idempotencyKey);
        if (duplicate != null) {
            return duplicateResponse(duplicate);
        }

        AccountDto receiver;
        try {
            ApiResponse<AccountDto> resolved = accountClient.resolveDirectory(request.getToAccountNumber().trim());
            receiver = resolved == null ? null : resolved.getData();
        } catch (FeignException.NotFound e) {
            throw new InvalidTransactionException("No account matches that number");
        }
        if (receiver == null) {
            throw new InvalidTransactionException("No account matches that number");
        }
        if (receiver.getId().equals(sender.getId())) {
            throw new InvalidTransactionException("Cannot transfer to the same account");
        }
        requireTransferCode(sender, receiver, request.getAmount(), confirmationId, transferCode);
        boolean composed = request.getDescription() == null || request.getDescription().isBlank();
        String description = composed
                ? "Transfer to " + request.getToAccountNumber().trim()
                : request.getDescription();
        return transferInternal(sender, receiver, request.getAmount(), description, idempotencyKey,
                composed ? "transfer_to" : null, composed ? request.getToAccountNumber().trim() : null);
    }

    public TransactionResponse transferInternal(AccountDto sender, AccountDto receiver, BigDecimal amount,
            String description, String idempotencyKey) {
        return transferInternal(sender, receiver, amount, description, idempotencyKey, null, null);
    }

    public TransactionResponse transferInternal(AccountDto sender, AccountDto receiver, BigDecimal amount,
            String description, String idempotencyKey, String descriptionCode, String descriptionParam) {
        Transaction alreadySent = findDuplicate(sender.getCustomerId(), idempotencyKey);
        if (alreadySent != null) {
            return duplicateResponse(alreadySent);
        }
        if (!sender.isActive()) {
            throw new TransferException("Sender account is not active");
        }
        if (!receiver.isActive()) {
            throw new TransferException("Receiver account is not active");
        }

        CustomerDto senderCustomer = getCustomerOrThrow(sender.getCustomerId());
        // An account looked up by its number comes back without its owner, because the lookup a
        // customer can make does not say whose account it is. The bank asks, with its own
        // credential, because it has to tell that customer their money arrived; and the record
        // itself is read as the bank too, since the sender's token cannot see someone else's.
        Long receiverCustomerId = receiver.getCustomerId() != null
                ? receiver.getCustomerId()
                : ownerOf(receiver.getId());
        CustomerDto receiverCustomer = getCustomerOrThrow(receiverCustomerId);

        // The ceiling and the row are decided together, before any money moves: the ceiling is
        // measured with the customer's own row locked, and the pending transfer is written to the
        // ledger while that lock is still held. A crash after this point leaves a row that says
        // what was being attempted, and a repeat of the same key is answered from it.
        Transaction senderTransaction;
        try {
            senderTransaction = transferLimitService.reserve(sender.getCustomerId(), amount,
                    () -> Transaction.builder()
                            .accountId(sender.getId())
                            .customerId(sender.getCustomerId())
                            .relatedAccountId(receiver.getId())
                            .counterpartyAccountNumber(receiver.getAccountNumber())
                            .amount(amount)
                            .type(TransactionType.TRANSFER)
                            .direction(TransactionDirection.OUT)
                            .status(TransactionStatus.PENDING)
                            .description(description)
                            .descriptionCode(descriptionCode)
                            .descriptionParam(descriptionParam)
                            .transactionDate(LocalDateTime.now())
                            .referenceNumber(newReference())
                            .idempotencyKey(idempotencyKey)
                            .build());
        } catch (DataIntegrityViolationException raced) {
            Transaction winner = findDuplicate(sender.getCustomerId(), idempotencyKey);
            if (winner != null) {
                return duplicateResponse(winner);
            }
            throw raced;
        }
        if (senderTransaction.getStatus() != TransactionStatus.PENDING) {
            return duplicateResponse(senderTransaction);
        }

        AccountDto updatedSender;
        try {
            updatedSender = debitAccount(sender.getId(), amount);
        } catch (RuntimeException debitFailure) {
            markRejected(senderTransaction);
            throw debitFailure;
        }

        try {
            creditAccount(receiver.getId(), amount);
        } catch (Exception creditFailure) {
            log.error("Transfer credit failed for receiver {}; compensating sender {}", receiver.getId(),
                    sender.getId(), creditFailure);
            try {
                creditAccount(sender.getId(), amount);
            } catch (Exception compensationFailure) {
                log.error("CRITICAL: compensation credit failed for account {} amount {}", sender.getId(),
                        amount, compensationFailure);
            }
            markRejected(senderTransaction);
            throw new TransferException("Transfer failed and the amount was returned to the sender");
        }

        senderTransaction.setStatus(TransactionStatus.COMPLETED);
        transactionRepository.save(senderTransaction);

        transactionRepository.save(Transaction.builder()
                .accountId(receiver.getId())
                .customerId(receiverCustomerId)
                .relatedAccountId(sender.getId())
                .counterpartyAccountNumber(sender.getAccountNumber())
                .amount(amount)
                .type(TransactionType.TRANSFER)
                .direction(TransactionDirection.IN)
                .status(TransactionStatus.COMPLETED)
                .description(description)
                .transactionDate(LocalDateTime.now())
                .referenceNumber(senderTransaction.getReferenceNumber())
                .build());

        postLedger(LedgerEntryKind.TRANSFER, senderTransaction,
                LedgerLeg.customer(sender.getId(), amount),
                LedgerLeg.customer(receiver.getId(), amount));

        notify(senderCustomer, "TRANSFER_SENT", "Transfer Successful",
                "Dear " + senderCustomer.getFirstName() + ", your transfer of "
                        + MoneyText.amount(amount) + " EGP to account "
                        + mask(receiver.getAccountNumber()) + " was successful.",
                java.util.Map.of("amount", MoneyText.amount(amount),
                        "account", mask(receiver.getAccountNumber())));
        notify(receiverCustomer, "TRANSFER_RECEIVED", "Received Transfer",
                "Dear " + receiverCustomer.getFirstName() + ", you have received "
                        + MoneyText.amount(amount) + " EGP from account "
                        + mask(sender.getAccountNumber()) + ".",
                java.util.Map.of("amount", MoneyText.amount(amount),
                        "account", mask(sender.getAccountNumber())));

        return buildResponse(senderTransaction, updatedSender.getBalance(), sender.getAccountNumber(),
                senderCustomer, "Transfer successful");
    }

    public AccountDto getAccountForInternal(Long accountId) {
        return getAccountOrThrow(accountId);
    }

    /**
     * The code step, when the customer asked for one or the amount is over the bank's ceiling.
     * It sits in front of the two endpoints a person uses; a scheduled transfer and a standing
     * order were authorised when they were set up and do not go through here.
     */
    private void requireTransferCode(AccountDto sender, AccountDto receiver, BigDecimal amount,
            String confirmationId, String transferCode) {
        if (com.bankingsystem.transaction.helper.TransferCodeRule.requiresCode(
                transferConfirmationService.isRequired(sender.getCustomerId()), amount, confirmationCeiling)) {
            transferConfirmationService.requireValidCode(sender.getCustomerId(), confirmationId, transferCode,
                    sender.getId(), receiver.getAccountNumber(), amount);
        }
    }

    /**
     * Resolves an account number for a caller inside this service, such as the scheduled
     * transfers service checking a destination while the customer is still looking at it.
     */
    public AccountDto resolveAccountForInternal(String accountNumber) {
        try {
            ApiResponse<AccountDto> resolved = accountClient.resolveDirectory(accountNumber);
            AccountDto account = resolved == null ? null : resolved.getData();
            if (account == null) {
                throw new AccountNotFoundException("No account matches that number");
            }
            return account;
        } catch (FeignException.NotFound e) {
            throw new AccountNotFoundException("No account matches that number");
        }
    }

    /** Sends a transfer the customer dated for later, through the same path as one made now. */
    public TransactionResponse executeScheduledTransfer(ScheduledTransfer scheduled) {
        AccountDto sender = getAccountOrThrow(scheduled.getFromAccountId());
        AccountDto receiver = getAccountOrThrow(scheduled.getToAccountId());
        return transferInternal(sender, receiver, scheduled.getAmount(),
                scheduled.getDescription() != null ? scheduled.getDescription() : "Scheduled transfer",
                "scheduled-transfer-" + scheduled.getId());
    }

    public void executeStandingOrder(com.bankingsystem.transaction.entity.StandingOrder order) {
        AccountDto sender = getAccountOrThrow(order.getFromAccountId());
        String idempotencyKey = "standing-order-" + order.getId() + "-" + order.getNextExecutionDate();
        if (findDuplicate(sender.getCustomerId(), idempotencyKey) != null) {
            log.info("Standing order {} for {} has already been paid", order.getId(), order.getNextExecutionDate());
            return;
        }
        AccountDto receiver = getAccountOrThrow(order.getToAccountId());
        transferInternal(sender, receiver, order.getAmount(),
                order.getDescription() != null ? order.getDescription() : "Standing order",
                idempotencyKey);
    }

    /**
     * The bill payment's debit. The ledger decides whether it already happened: the caller wrote
     * the bill down first, so a retry after a lost answer finds the money already moved here and
     * is answered from the ledger instead of being charged a second time.
     */
    public void executeBillDebit(Long customerId, Long accountId, BigDecimal amount, String description,
            String descriptionCode, String billerName, String billReference, String idempotencyKey) {
        if (billDebitApplied(customerId, idempotencyKey)) {
            log.info("The bill debit {} on account {} is already in the ledger", idempotencyKey, accountId);
            return;
        }
        Transaction bill = Transaction.builder()
                .accountId(accountId)
                .customerId(customerId)
                .amount(amount)
                .type(TransactionType.BILL_PAYMENT)
                .direction(TransactionDirection.OUT)
                .status(TransactionStatus.PENDING)
                .description(description)
                .descriptionCode(descriptionCode)
                .descriptionParam(billerName)
                .descriptionParam2(billReference)
                .transactionDate(LocalDateTime.now())
                .referenceNumber(newReference())
                .idempotencyKey(idempotencyKey)
                .build();
        try {
            bill = transactionReservation.reserve(bill);
        } catch (DataIntegrityViolationException raced) {
            log.info("The bill debit {} on account {} was already taken", idempotencyKey, accountId);
            return;
        }

        AccountDto updated;
        try {
            updated = debitAccount(accountId, amount);
        } catch (RuntimeException debitFailure) {
            markRejected(bill);
            throw debitFailure;
        }
        bill.setStatus(TransactionStatus.COMPLETED);
        transactionRepository.save(bill);
        postLedger(LedgerEntryKind.BILL_PAYMENT, bill,
                LedgerLeg.customer(accountId, amount),
                LedgerLeg.treasury(TreasuryAccount.BILLERS_CLEARING, amount));
        log.info("Bill debit of {} on account {} new balance {}", amount, accountId, updated.getBalance());
    }

    /** Whether this customer's ledger already holds the debit for that request key. */
    public boolean billDebitApplied(Long customerId, String idempotencyKey) {
        if (customerId == null || idempotencyKey == null || idempotencyKey.isBlank()) {
            return false;
        }
        Transaction applied = transactionRepository
                .findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey).orElse(null);
        if (applied == null) {
            return false;
        }
        if (applied.getType() != TransactionType.BILL_PAYMENT) {
            throw new InvalidTransactionException("That request key was already used for another transaction");
        }
        return true;
    }

    public PageResponse<TransactionResponse> getAccountHistory(Long accountId, LocalDateTime from, LocalDateTime to,
            int page, int size) {
        return searchAccountHistory(accountId, from, to, null, null, null, null, page, size);
    }

    /**
     * The account's transactions, narrowed by what the person asked for: a period, a type, an
     * amount range, or a word that appears in the description or the reference.
     */
    public PageResponse<TransactionResponse> searchAccountHistoryForStaff(Long accountId, int page, int size) {
        PageRequest pageable = PageRequest.of(page, Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "transactionDate"));
        Page<TransactionResponse> found = transactionRepository.findAll(matching(accountId, null, null, null, null, null, null), pageable)
                .map(t -> buildResponse(t, null, null, null, null));
        return new PageResponse<>(found.getContent(), found.getNumber(), found.getSize(),
                found.getTotalElements(), found.getTotalPages());
    }

    public PageResponse<TransactionResponse> searchAccountHistory(Long accountId, LocalDateTime from, LocalDateTime to,
            TransactionType type, BigDecimal minAmount, BigDecimal maxAmount, String search,
            int page, int size) {
        AccountDto account = getAccountOrThrow(accountId);
        CallerIdentity.requireOwnership(account.getCustomerId());
        PageRequest pageable = PageRequest.of(page, Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "transactionDate"));
        Page<TransactionResponse> found = transactionRepository.findAll(
                matching(accountId, from, to, type, minAmount, maxAmount, search), pageable)
                .map(t -> buildResponse(t, null, account.getAccountNumber(), null, null));
        return new PageResponse<>(found.getContent(), found.getNumber(), found.getSize(),
                found.getTotalElements(), found.getTotalPages());
    }

    /**
     * The filters as one specification. Each filter is only added when the person set it, so a
     * request with no filters asks the database nothing beyond the account, and no null travels
     * into the query as a typed parameter.
     */
    private Specification<Transaction> matching(Long accountId, LocalDateTime from, LocalDateTime to,
            TransactionType type, BigDecimal minAmount, BigDecimal maxAmount, String search) {
        return (root, query, builder) -> {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(builder.equal(root.get("accountId"), accountId));
            if (from != null) {
                conditions.add(builder.greaterThanOrEqualTo(root.get("transactionDate"), from));
            }
            if (to != null) {
                conditions.add(builder.lessThanOrEqualTo(root.get("transactionDate"), to));
            }
            if (type != null) {
                conditions.add(builder.equal(root.get("type"), type));
            }
            if (minAmount != null) {
                conditions.add(builder.greaterThanOrEqualTo(root.get("amount"), minAmount));
            }
            if (maxAmount != null) {
                conditions.add(builder.lessThanOrEqualTo(root.get("amount"), maxAmount));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                conditions.add(builder.or(
                        builder.like(builder.lower(root.get("description")), pattern),
                        builder.like(builder.lower(root.get("referenceNumber")), pattern)));
            }
            return builder.and(conditions.toArray(new Predicate[0]));
        };
    }

    /**
     * The statement the page prints and the file an accountant reads, from one calculation: the
     * opening balance, every row with the balance it left behind, and the closing balance.
     */
    public AccountStatementResponse getAccountStatement(Long accountId, LocalDateTime from, LocalDateTime to,
            int limit) {
        AccountDto account = getAccountOrThrow(accountId);
        CallerIdentity.requireOwnership(account.getCustomerId());
        return buildStatement(account, from, to, Math.min(Math.max(limit, 1), MAX_STATEMENT_ROWS));
    }

    /**
     * The same statement the page shows, printed as a PDF by the bank rather than by the browser's
     * print dialog. It carries the customer's own name, the account number masked exactly as the
     * screen masks it, and the period's opening and closing balances, so the paper reconciles with
     * the page. The language is the language the customer is reading the account in.
     */
    public byte[] getAccountStatementPdf(Long accountId, LocalDateTime from, LocalDateTime to,
            StatementLanguage language) {
        AccountDto account = getAccountOrThrow(accountId);
        CallerIdentity.requireOwnership(account.getCustomerId());
        AccountStatementResponse statement = buildStatement(account, from, to, MAX_STATEMENT_ROWS);
        CustomerDto customer = getCustomerOrThrow(account.getCustomerId());
        return statementPdfService.render(statement, customer.getFullName(), language);
    }

    private AccountStatementResponse buildStatement(AccountDto account, LocalDateTime from, LocalDateTime to,
            int rowLimit) {
        LocalDateTime start = from == null ? LocalDateTime.of(1970, 1, 1, 0, 0) : from;
        LocalDateTime end = to == null ? LocalDateTime.now() : to;
        return AccountStatementBuilder.build(account.getId(), mask(account.getAccountNumber()), account.getBalance(),
                start, end, rowLimit,
                transactionRepository.findByAccountIdOrderByTransactionDateAscIdAsc(account.getId()));
    }

    /**
     * A CSV an accountant can reconcile: every row carries its direction, a signed amount, the
     * balance after it, and the period's opening and closing balance. Text is quoted the way RFC
     * 4180 says, so a comma, a quote or a line break inside a description cannot start a new row.
     */
    public String getAccountStatementCsv(Long accountId, LocalDateTime from, LocalDateTime to) {
        AccountDto account = getAccountOrThrow(accountId);
        CallerIdentity.requireOwnership(account.getCustomerId());
        AccountStatementResponse statement = buildStatement(account, from, to, Integer.MAX_VALUE);
        DateTimeFormatter stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

        StringBuilder csv = new StringBuilder("\uFEFF");
        csvRow(csv, "Account", statement.getAccountNumber());
        csvRow(csv, "Period from", stamp.format(statement.getFrom()));
        csvRow(csv, "Period to", stamp.format(statement.getTo()));
        csvRow(csv, "Opening balance", statement.getOpeningBalance().toPlainString());
        csvRow(csv, "Closing balance", statement.getClosingBalance().toPlainString());
        csvRow(csv, "Transactions", String.valueOf(statement.getTotalRows()));
        csvRow(csv, "Date", "Direction", "Type", "Status", "Reference", "Amount", "Signed amount", "Balance",
                "Description", "Source", "Source reference");

        for (StatementLine line : statement.getRows()) {
            csvRow(csv,
                    line.getDate() == null ? "" : stamp.format(line.getDate()),
                    line.getDirection(),
                    readableType(line.getType()),
                    readableStatus(line.getStatus()),
                    line.getReference(),
                    line.getAmount().toPlainString(),
                    signedText(line.getSignedAmount()),
                    line.getBalance().toPlainString(),
                    line.getDescription(),
                    readableSource(line.getSource()),
                    line.getSourceReference());
        }
        return csv.toString();
    }

    private static void csvRow(StringBuilder csv, String... fields) {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append(csvField(fields[i]));
        }
        csv.append("\r\n");
    }

    private static String csvField(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.indexOf(',') >= 0 || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0
                || value.startsWith(" ") || value.endsWith(" ");
        String escaped = value.replace("\"", "\"\"");
        return needsQuotes ? "\"" + escaped + "\"" : escaped;
    }

    private static String signedText(BigDecimal value) {
        BigDecimal amount = value == null ? BigDecimal.ZERO : value;
        return amount.signum() < 0 ? amount.toPlainString() : "+" + amount.toPlainString();
    }

    private static String readableType(String type) {
        if (type == null) {
            return "";
        }
        return switch (type) {
            case "DEPOSIT" -> "Deposit";
            case "DEPOSIT_REVERSAL" -> "Deposit reversal";
            case "LOAN_DISBURSEMENT" -> "Loan paid out";
            case "LOAN_REPAYMENT" -> "Loan repayment";
            case "WITHDRAWAL" -> "Withdrawal";
            case "TRANSFER" -> "Transfer";
            case "BILL_PAYMENT" -> "Bill payment";
            default -> type;
        };
    }

    private static String readableSource(String source) {
        if (source == null) {
            return "";
        }
        return switch (source) {
            case "CASH" -> "Cash at branch";
            case "CHEQUE" -> "Cheque";
            case "INCOMING_TRANSFER" -> "Incoming transfer";
            default -> source;
        };
    }

    private static String readableStatus(String status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case "PENDING" -> "Pending";
            case "COMPLETED" -> "Completed";
            case "REJECTED" -> "Rejected";
            case "REVERSED" -> "Reversed";
            default -> status;
        };
    }

    public List<TransactionResponse> getTransactionsByAccountId(Long accountId) {
        AccountDto account = getAccountOrThrow(accountId);
        CallerIdentity.requireOwnership(account.getCustomerId());
        return transactionRepository.findByAccountId(accountId).stream()
                .map(t -> buildResponse(t, null, account.getAccountNumber(), null, null))
                .toList();
    }

    public List<TransactionResponse> getTransactionsBetweenDates(TransactionDateRangeRequest dateRangeRequest) {
        if (!CallerIdentity.isAdmin()) {
            throw new ForbiddenOperationException("Only administrators can search across all transactions");
        }
        return transactionRepository.findByTransactionDateBetween(dateRangeRequest.getFrom(), dateRangeRequest.getTo())
                .stream()
                .map(t -> buildResponse(t, null, null, null, null))
                .toList();
    }

    private void validate(Long accountId, BigDecimal amount) {
        if (accountId == null || amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidTransactionException("Account id and a positive amount are required");
        }
    }

    private Long ownerOf(Long accountId) {
        ApiResponse<Long> owner = accountClient.internalOwner(accountId, internalCallToken.value());
        if (owner == null || !owner.isSuccess() || owner.getData() == null) {
            throw new IllegalStateException("The account service could not say whose account " + accountId + " is");
        }
        return owner.getData();
    }

    /** The row that was written before the money moved, marked with the outcome. */
    private void markRejected(Transaction row) {
        row.setStatus(TransactionStatus.REJECTED);
        row.setIdempotencyKey(null);
        transactionRepository.save(row);
    }

    /**
     * A repeat of a request this customer already made, found in their own ledger. The key is
     * looked up with the customer, never on its own: another customer picking the same key is
     * not a retry of this one, and must not be answered with this one's transaction.
     */
    private Transaction findDuplicate(Long customerId, String idempotencyKey) {
        if (customerId == null || idempotencyKey == null || idempotencyKey.isBlank()) {
            return null;
        }
        return transactionRepository.findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey).orElse(null);
    }

    private TransactionResponse duplicateResponse(Transaction existing) {
        TransactionResponse response = buildResponse(existing, null, null, null, null);
        response.setMessage("Duplicate request: returning the original transaction");
        return response;
    }

    private Transaction saveTransaction(Transaction transaction, String idempotencyKey) {
        try {
            return transactionRepository.save(transaction);
        } catch (DataIntegrityViolationException e) {
            if (idempotencyKey != null) {
                Transaction existing = transactionRepository
                        .findByCustomerIdAndIdempotencyKey(transaction.getCustomerId(), idempotencyKey).orElse(null);
                if (existing != null) {
                    return existing;
                }
            }
            throw e;
        }
    }

    private AccountDto getAccountOrThrow(Long id) {
        try {
            ApiResponse<AccountDto> response = accountClient.getAccountById(id);
            if (response == null || !response.isSuccess() || response.getData() == null) {
                throw new InvalidTransactionException("Account not found for id: " + id);
            }
            return response.getData();
        } catch (FeignException.NotFound e) {
            throw new InvalidTransactionException("Account not found for id: " + id);
        } catch (FeignException.Forbidden e) {
            throw new ForbiddenOperationException("You do not have access to this account");
        } catch (FeignException e) {
            throw new IllegalStateException("Account service is unavailable");
        }
    }

    private CustomerDto getCustomerOrThrow(Long id) {
        ApiResponse<CustomerDto> response = customerClient.getCustomerById(id);
        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new InvalidTransactionException("Customer not found for id: " + id);
        }
        return response.getData();
    }

    private AccountDto debitAccount(Long accountId, BigDecimal amount) {
        try {
            ApiResponse<AccountDto> response = accountClient.debit(accountId, new AmountRequest(amount));
            if (response == null || !response.isSuccess() || response.getData() == null) {
                throw new IllegalStateException(
                        "The account service answered without the account " + accountId);
            }
            return response.getData();
        } catch (FeignException.UnprocessableEntity e) {
            throw new InsufficientBalanceException("Insufficient balance");
        } catch (FeignException.Forbidden e) {
            throw new InvalidTransactionException("The account service refused to move money on account "
                    + accountId + " for this caller");
        } catch (FeignException e) {
            throw new IllegalStateException("The account service answered " + e.status()
                    + " for account " + accountId + ": " + e.contentUTF8(), e);
        }
    }

    /**
     * Money is added to an account only with the bank's own credential: the account on the other
     * side of a transfer belongs to someone else, and the authorisation for that happened here,
     * against the caller's token, before this point.
     */
    private AccountDto creditAccount(Long accountId, BigDecimal amount) {
        try {
            ApiResponse<AccountDto> response = accountClient.internalCredit(accountId, new AmountRequest(amount),
                    internalCallToken.value());
            if (response == null || !response.isSuccess() || response.getData() == null) {
                throw new IllegalStateException(
                        "The account service answered without the account " + accountId);
            }
            return response.getData();
        } catch (FeignException.Forbidden e) {
            throw new ForbiddenOperationException("You do not have access to this account");
        } catch (FeignException e) {
            throw new IllegalStateException("The account service answered " + e.status()
                    + " for account " + accountId + ": " + e.contentUTF8(), e);
        }
    }

    private TransactionResponse buildResponse(Transaction transaction, BigDecimal balanceAfter, String accountNumber,
            CustomerDto customer, String message) {
        return TransactionResponse.builder()
                .transactionId(String.valueOf(transaction.getId()))
                .accountId(transaction.getAccountId())
                .relatedAccountId(transaction.getRelatedAccountId())
                .amount(transaction.getAmount())
                .balanceAfterTransaction(balanceAfter)
                .transactionType(transaction.getType().name())
                .direction(transaction.getDirection() == null ? null : transaction.getDirection().name())
                .transactionStatus(transaction.getStatus().name())
                .transactionDate(transaction.getTransactionDate())
                .referenceNumber(transaction.getReferenceNumber())
                .source(transaction.getDepositSource() == null ? null : transaction.getDepositSource().name())
                .sourceReference(transaction.getSourceReference())
                .operator(transaction.getOperatorUsername())
                .reversalOf(transaction.getReversalOfId() == null ? null
                        : String.valueOf(transaction.getReversalOfId()))
                .reversalReason(transaction.getReversalReason())
                .ledgerEntry(transaction.getLedgerEntryId() == null ? null
                        : String.valueOf(transaction.getLedgerEntryId()))
                .customerName(customer == null ? null : customer.getFullName())
                .accountNumber(accountNumber == null ? null : mask(accountNumber))
                .success(transaction.getStatus() == TransactionStatus.COMPLETED)
                .message(message)
                .build();
    }

    /**
     * The notice the customer reads. The type names the sentence and the facts fill it in, so the
     * inbox entry can say what happened in the reader's language instead of falling back to the
     * generic line; the composed message stays as the record of what was sent.
     */
    private void notify(CustomerDto customer, String type, String title, String message,
            java.util.Map<String, String> facts) {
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
            log.error("Failed to send notification to customer {}", customer.getId(), e);
        }
    }

    private void postLedger(LedgerEntryKind kind, Transaction row, LedgerLeg debit, LedgerLeg credit) {
        try {
            ledgerService.post(kind, row.getId(), CallerIdentity.username(), null, debit, credit);
        } catch (RuntimeException postingFailure) {
            log.error("The ledger entry for transaction {} could not be posted", row.getId(), postingFailure);
            throw postingFailure;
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

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
