package com.bankingsystem.transaction.service;

import com.bankingsystem.transaction.client.AccountClient;
import com.bankingsystem.transaction.client.CustomerClient;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.*;
import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.entity.TransactionType;
import com.bankingsystem.transaction.exception.ForbiddenOperationException;
import com.bankingsystem.transaction.exception.InsufficientBalanceException;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.exception.TransferException;
import com.bankingsystem.transaction.helper.ApiResponse;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.TransactionRepo;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TransactionService {

    private final TransactionRepo transactionRepo;
    private final AccountClient accountClient;
    private final CustomerClient customerClient;
    private final NotificationClient notificationClient;

    public TransactionResponse deposit(DepositRequest request, String idempotencyKey) {
        validate(request == null ? null : request.getAccountId(), request == null ? null : request.getAmount());

        Transaction duplicate = findDuplicate(idempotencyKey);
        if (duplicate != null) {
            return duplicateResponse(duplicate);
        }

        BankAccountDto account = getAccountOrThrow(request.getAccountId());
        CallerIdentity.requireOwnership(account.getCustomerId());
        if (!account.isActive()) {
            throw new InvalidTransactionException("Cannot deposit to an inactive account");
        }
        CustomerDto customer = getCustomerOrThrow(account.getCustomerId());

        BankAccountDto updated = creditAccount(account.getId(), request.getAmount());

        Transaction transaction = saveTransaction(Transaction.builder()
                .accountId(account.getId())
                .amount(request.getAmount())
                .type(TransactionType.DEPOSIT)
                .status(TransactionStatus.SUCCESS)
                .description(request.getDescription())
                .transactionDate(LocalDateTime.now())
                .referenceNumber(newReference())
                .idempotencyKey(idempotencyKey)
                .build(), idempotencyKey);

        notify(customer, "Deposit Successful",
                "Dear " + customer.getFirstName() + ", your deposit of " + request.getAmount() + " was successful.");

        return buildResponse(transaction, updated.getBalance(), account.getAccountNumber(), customer,
                "Deposit successful");
    }

    public TransactionResponse withdraw(WithdrawRequest request, String idempotencyKey) {
        validate(request == null ? null : request.getAccountId(), request == null ? null : request.getAmount());

        Transaction duplicate = findDuplicate(idempotencyKey);
        if (duplicate != null) {
            return duplicateResponse(duplicate);
        }

        BankAccountDto account = getAccountOrThrow(request.getAccountId());
        CallerIdentity.requireOwnership(account.getCustomerId());
        if (!account.isActive()) {
            throw new InvalidTransactionException("Cannot withdraw from an inactive account");
        }
        CustomerDto customer = getCustomerOrThrow(account.getCustomerId());

        BankAccountDto updated = debitAccount(account.getId(), request.getAmount());

        Transaction transaction = saveTransaction(Transaction.builder()
                .accountId(account.getId())
                .amount(request.getAmount())
                .type(TransactionType.WITHDRAWAL)
                .status(TransactionStatus.SUCCESS)
                .description(request.getDescription())
                .transactionDate(LocalDateTime.now())
                .referenceNumber(newReference())
                .idempotencyKey(idempotencyKey)
                .build(), idempotencyKey);

        notify(customer, "Withdrawal Successful",
                "Dear " + customer.getFirstName() + ", your withdrawal of " + request.getAmount()
                        + " was successful.");

        return buildResponse(transaction, updated.getBalance(), account.getAccountNumber(), customer,
                "Withdrawal successful");
    }

    public TransactionResponse transfer(TransferRequest request, String idempotencyKey) {
        if (request == null || request.getFromAccountId() == null || request.getToAccountId() == null
                || request.getAmount() == null || request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidTransactionException("Invalid transfer request");
        }
        if (request.getFromAccountId().equals(request.getToAccountId())) {
            throw new InvalidTransactionException("Cannot transfer to the same account");
        }

        Transaction duplicate = findDuplicate(idempotencyKey);
        if (duplicate != null) {
            return duplicateResponse(duplicate);
        }

        BankAccountDto sender = getAccountOrThrow(request.getFromAccountId());
        CallerIdentity.requireOwnership(sender.getCustomerId());
        return transferInternal(sender, getAccountOrThrow(request.getToAccountId()), request.getAmount(),
                request.getDescription(), idempotencyKey);
    }

    public TransactionResponse transferInternal(BankAccountDto sender, BankAccountDto receiver, BigDecimal amount,
            String description, String idempotencyKey) {
        TransferRequest shim = null;
        if (!sender.isActive()) {
            throw new TransferException("Sender account is not active");
        }
        if (!receiver.isActive()) {
            throw new TransferException("Receiver account is not active");
        }

        CustomerDto senderCustomer = getCustomerOrThrow(sender.getCustomerId());
        CustomerDto receiverCustomer = getCustomerOrThrow(receiver.getCustomerId());

        BankAccountDto updatedSender = debitAccount(sender.getId(), amount);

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
            saveTransaction(Transaction.builder()
                    .accountId(sender.getId())
                    .relatedAccountId(receiver.getId())
                    .amount(amount)
                    .type(TransactionType.TRANSFER)
                    .status(TransactionStatus.FAILED)
                    .description(description)
                    .transactionDate(LocalDateTime.now())
                    .referenceNumber(newReference())
                    .idempotencyKey(idempotencyKey)
                    .build(), null);
            throw new TransferException("Transfer failed and the amount was returned to the sender");
        }

        Transaction senderTransaction = saveTransaction(Transaction.builder()
                .accountId(sender.getId())
                .relatedAccountId(receiver.getId())
                .amount(amount)
                .type(TransactionType.TRANSFER)
                .status(TransactionStatus.SUCCESS)
                .description(description)
                .transactionDate(LocalDateTime.now())
                .referenceNumber(newReference())
                .idempotencyKey(idempotencyKey)
                .build(), idempotencyKey);

        transactionRepo.save(Transaction.builder()
                .accountId(receiver.getId())
                .relatedAccountId(sender.getId())
                .amount(amount)
                .type(TransactionType.TRANSFER)
                .status(TransactionStatus.SUCCESS)
                .description(description)
                .transactionDate(LocalDateTime.now())
                .referenceNumber(senderTransaction.getReferenceNumber())
                .build());

        notify(senderCustomer, "Transfer Successful",
                "Dear " + senderCustomer.getFirstName() + ", your transfer of " + amount
                        + " to account " + mask(receiver.getAccountNumber()) + " was successful.");
        notify(receiverCustomer, "Received Transfer",
                "Dear " + receiverCustomer.getFirstName() + ", you have received " + amount
                        + " from account " + mask(sender.getAccountNumber()) + ".");

        return buildResponse(senderTransaction, updatedSender.getBalance(), sender.getAccountNumber(),
                senderCustomer, "Transfer successful");
    }

    public BankAccountDto getAccountForInternal(Long accountId) {
        return getAccountOrThrow(accountId);
    }

    public void executeStandingOrder(com.bankingsystem.transaction.entity.StandingOrder order) {
        BankAccountDto sender = getAccountOrThrow(order.getFromAccountId());
        BankAccountDto receiver = getAccountOrThrow(order.getToAccountId());
        transferInternal(sender, receiver, order.getAmount(),
                order.getDescription() != null ? order.getDescription() : "Standing order",
                "standing-order-" + order.getId() + "-" + order.getNextExecutionDate());
    }

    public void executeBillDebit(Long accountId, BigDecimal amount, String description, String idempotencyKey) {
        BankAccountDto updated = debitAccount(accountId, amount);
        saveTransaction(Transaction.builder()
                .accountId(accountId)
                .amount(amount)
                .type(TransactionType.BILL_PAYMENT)
                .status(TransactionStatus.SUCCESS)
                .description(description)
                .transactionDate(LocalDateTime.now())
                .referenceNumber(newReference())
                .idempotencyKey(idempotencyKey)
                .build(), null);
        log.info("Bill debit of {} on account {} new balance {}", amount, accountId, updated.getBalance());
    }

    public Page<TransactionResponse> getAccountHistory(Long accountId, LocalDateTime from, LocalDateTime to,
            int page, int size) {
        BankAccountDto account = getAccountOrThrow(accountId);
        CallerIdentity.requireOwnership(account.getCustomerId());
        PageRequest pageable = PageRequest.of(page, Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "transactionDate"));
        Page<Transaction> transactions = (from != null && to != null)
                ? transactionRepo.findByAccountIdAndTransactionDateBetween(accountId, from, to, pageable)
                : transactionRepo.findByAccountId(accountId, pageable);
        return transactions.map(t -> buildResponse(t, null, account.getAccountNumber(), null, null));
    }

    public String getAccountStatementCsv(Long accountId, LocalDateTime from, LocalDateTime to) {
        BankAccountDto account = getAccountOrThrow(accountId);
        CallerIdentity.requireOwnership(account.getCustomerId());
        if (from == null) {
            from = LocalDateTime.of(1970, 1, 1, 0, 0);
        }
        if (to == null) {
            to = LocalDateTime.now();
        }
        List<Transaction> transactions = transactionRepo
                .findByAccountIdAndTransactionDateBetweenOrderByTransactionDateAsc(accountId, from, to);
        StringBuilder csv = new StringBuilder("date,reference,type,status,amount,related_account,description\n");
        for (Transaction t : transactions) {
            csv.append(t.getTransactionDate()).append(',')
                    .append(nullSafe(t.getReferenceNumber())).append(',')
                    .append(t.getType()).append(',')
                    .append(t.getStatus()).append(',')
                    .append(t.getAmount()).append(',')
                    .append(t.getRelatedAccountId() == null ? "" : t.getRelatedAccountId()).append(',')
                    .append(nullSafe(t.getDescription()).replace(",", " ")).append('\n');
        }
        return csv.toString();
    }

    public List<TransactionResponse> getTransactionsByAccountId(Long accountId) {
        BankAccountDto account = getAccountOrThrow(accountId);
        CallerIdentity.requireOwnership(account.getCustomerId());
        return transactionRepo.findByAccountId(accountId).stream()
                .map(t -> buildResponse(t, null, account.getAccountNumber(), null, null))
                .toList();
    }

    public List<TransactionResponse> getTransactionsBetweenDates(TransactionDateRangeRequest dateRangeRequest) {
        if (!CallerIdentity.isAdmin()) {
            throw new ForbiddenOperationException("Only administrators can search across all transactions");
        }
        return transactionRepo.findByTransactionDateBetween(dateRangeRequest.getFrom(), dateRangeRequest.getTo())
                .stream()
                .map(t -> buildResponse(t, null, null, null, null))
                .toList();
    }

    private void validate(Long accountId, BigDecimal amount) {
        if (accountId == null || amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidTransactionException("Account id and a positive amount are required");
        }
    }

    private Transaction findDuplicate(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return null;
        }
        return transactionRepo.findByIdempotencyKey(idempotencyKey).orElse(null);
    }

    private TransactionResponse duplicateResponse(Transaction existing) {
        TransactionResponse response = buildResponse(existing, null, null, null, null);
        response.setMessage("Duplicate request: returning the original transaction");
        return response;
    }

    private Transaction saveTransaction(Transaction transaction, String idempotencyKey) {
        try {
            return transactionRepo.save(transaction);
        } catch (DataIntegrityViolationException e) {
            if (idempotencyKey != null) {
                Transaction existing = transactionRepo.findByIdempotencyKey(idempotencyKey).orElse(null);
                if (existing != null) {
                    return existing;
                }
            }
            throw e;
        }
    }

    private BankAccountDto getAccountOrThrow(Long id) {
        try {
            ApiResponse<BankAccountDto> response = accountClient.getAccountById(id);
            if (response == null || !response.isSuccess() || response.getData() == null) {
                throw new InvalidTransactionException("Account not found for id: " + id);
            }
            return response.getData();
        } catch (FeignException.NotFound e) {
            throw new InvalidTransactionException("Account not found for id: " + id);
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

    private BankAccountDto debitAccount(Long accountId, BigDecimal amount) {
        try {
            ApiResponse<BankAccountDto> response = accountClient.debit(accountId, new AmountRequest(amount));
            if (response == null || !response.isSuccess() || response.getData() == null) {
                throw new IllegalStateException("Account service is unavailable");
            }
            return response.getData();
        } catch (FeignException.UnprocessableEntity e) {
            throw new InsufficientBalanceException("Insufficient balance");
        } catch (FeignException e) {
            throw new IllegalStateException("Account service is unavailable");
        }
    }

    private BankAccountDto creditAccount(Long accountId, BigDecimal amount) {
        ApiResponse<BankAccountDto> response = accountClient.credit(accountId, new AmountRequest(amount));
        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new IllegalStateException("Account service is unavailable");
        }
        return response.getData();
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
                .transactionStatus(transaction.getStatus().name())
                .transactionDate(transaction.getTransactionDate())
                .referenceNumber(transaction.getReferenceNumber())
                .customerName(customer == null ? null : customer.getFullName())
                .accountNumber(accountNumber == null ? null : mask(accountNumber))
                .success(transaction.getStatus() == TransactionStatus.SUCCESS)
                .message(message)
                .build();
    }

    private void notify(CustomerDto customer, String title, String message) {
        try {
            notificationClient.createNotification(CreateNotificationDto.builder()
                    .customerId(customer.getId())
                    .customerEmail(customer.getEmail())
                    .title(title)
                    .type("TRANSACTION")
                    .message(message)
                    .build());
        } catch (Exception e) {
            log.error("Failed to send notification to customer {}", customer.getId(), e);
        }
    }

    private String newReference() {
        return "TXN-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    private String mask(String accountNumber) {
        if (accountNumber == null || accountNumber.length() <= 4) {
            return accountNumber;
        }
        return "****" + accountNumber.substring(accountNumber.length() - 4);
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
