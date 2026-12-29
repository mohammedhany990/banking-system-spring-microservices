package com.bankingsystem.transaction.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.MoneyText;
import com.bankingsystem.contract.ServiceSecret;
import com.bankingsystem.transaction.client.AccountClient;
import com.bankingsystem.transaction.client.CustomerClient;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.CustomerDto;
import com.bankingsystem.transaction.dto.TransferCodeEmailDto;
import com.bankingsystem.transaction.dto.TransferConfirmationResponse;
import com.bankingsystem.transaction.entity.TransferConfirmation;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.exception.TransferCodeNotSentException;
import com.bankingsystem.transaction.exception.TransferCodeRejectedException;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.TransferConfirmationRepository;
import com.bankingsystem.transaction.repository.TransferLimitRepository;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;

/**
 * The code step before a transfer. The customer asks for a code for one specific transfer, the
 * code goes out by email through the notification service, and the transfer is refused until
 * that code comes back. A code works once, stops working after ten minutes, and a wrong guess
 * does not use it up; after five wrong guesses it stops being accepted at all.
 */
@Service
@Slf4j
public class TransferConfirmationService {

    private static final Duration LIFETIME = Duration.ofMinutes(10);
    private static final int MAX_ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final TransferConfirmationRepository confirmationRepository;
    private final TransferLimitRepository transferLimitRepository;
    private final AccountClient accountClient;
    private final CustomerClient customerClient;
    private final NotificationClient notificationClient;
    private final String notificationToken;

    public TransferConfirmationService(
            TransferConfirmationRepository confirmationRepository,
            TransferLimitRepository transferLimitRepository,
            AccountClient accountClient,
            CustomerClient customerClient,
            NotificationClient notificationClient,
            @Value("${INTERNAL_NOTIFICATION_TOKEN:${PASSWORD_RESET_NOTIFICATION_TOKEN:}}") String notificationToken) {
        this.confirmationRepository = confirmationRepository;
        this.transferLimitRepository = transferLimitRepository;
        this.accountClient = accountClient;
        this.customerClient = customerClient;
        this.notificationClient = notificationClient;
        this.notificationToken = ServiceSecret.require("INTERNAL_NOTIFICATION_TOKEN", notificationToken, 32);
    }

    /** Whether this customer asked to be sent a code before every transfer. */
    public boolean isRequired(Long customerId) {
        return transferLimitRepository.findByCustomerId(customerId)
                .map(limit -> limit.isConfirmTransfers())
                .orElse(false);
    }

    @Transactional
    public TransferConfirmationResponse request(Long fromAccountId, String toAccountNumber, BigDecimal amount,
            String description) {
        Long customerId = requireCustomer();
        if (fromAccountId == null || toAccountNumber == null || toAccountNumber.isBlank()
                || amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidTransactionException(
                    "A source account, a destination account number and a positive amount are required");
        }
        AccountDto from = accountOf(fromAccountId);
        CallerIdentity.requireOwnership(from.getCustomerId());
        AccountDto to = resolve(toAccountNumber.trim());
        if (to.getId().equals(from.getId())) {
            throw new InvalidTransactionException("Cannot transfer to the same account");
        }
        CustomerDto customer = customerOf(customerId);

        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        String salt = HexFormat.of().formatHex(randomBytes(16));
        TransferConfirmation confirmation = confirmationRepository.save(TransferConfirmation.builder()
                .customerId(customerId)
                .fromAccountId(from.getId())
                .toAccountNumber(to.getAccountNumber())
                .amount(amount)
                .description(description)
                .codeSalt(salt)
                .codeHash(hash(salt, code))
                .attempts(0)
                .expiresAt(LocalDateTime.now().plus(LIFETIME))
                .createdAt(LocalDateTime.now())
                .build());
        sendCode(customer, code, amount);
        log.info("Transfer code challenge {} opened for customer {}, expires {}",
                confirmation.getId(), customerId, confirmation.getExpiresAt());
        return new TransferConfirmationResponse(confirmation.getId(), confirmation.getExpiresAt());
    }

    /**
     * Refuses the transfer unless this customer's challenge is open and the code matches it.
     * A matching code is used up; a wrong one is counted and left in place.
     */
    @Transactional
    public void requireValidCode(Long customerId, String confirmationId, String code,
            Long fromAccountId, String toAccountNumber, BigDecimal amount) {
        if (confirmationId == null || confirmationId.isBlank() || code == null || code.isBlank()) {
            throw new TransferCodeRejectedException(TransferCodeRejectedException.REQUIRED,
                    "This transfer needs the code we emailed you");
        }
        Long id;
        try {
            id = Long.valueOf(confirmationId.trim());
        } catch (NumberFormatException notANumber) {
            throw new TransferCodeRejectedException(TransferCodeRejectedException.REQUIRED,
                    "This transfer needs the code we emailed you");
        }
        TransferConfirmation confirmation = confirmationRepository.findByIdAndCustomerId(id, customerId)
                .orElseThrow(() -> new TransferCodeRejectedException(
                        TransferCodeRejectedException.REQUIRED, "This transfer needs the code we emailed you"));
        if (confirmation.getUsedAt() != null) {
            throw new TransferCodeRejectedException(TransferCodeRejectedException.USED,
                    "That code has already been used; ask for a new one");
        }
        if (confirmation.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new TransferCodeRejectedException(TransferCodeRejectedException.EXPIRED,
                    "That code has expired; ask for a new one");
        }
        if (confirmation.getAttempts() >= MAX_ATTEMPTS) {
            throw new TransferCodeRejectedException(TransferCodeRejectedException.LOCKED,
                    "Too many wrong codes; ask for a new one");
        }
        // A code answers one question: this amount, from this account, to that one. Anything
        // else about the transfer changing after the email arrives makes the code void.
        boolean sameTransfer = confirmation.getFromAccountId().equals(fromAccountId)
                && confirmation.getToAccountNumber().equals(toAccountNumber)
                && amount != null
                && confirmation.getAmount().compareTo(amount) == 0;
        if (!sameTransfer) {
            throw new TransferCodeRejectedException(TransferCodeRejectedException.MISMATCH,
                    "That code was sent for a different transfer; ask for a new one");
        }
        String submitted = hash(confirmation.getCodeSalt(), code.trim());
        if (!submitted.equals(confirmation.getCodeHash())) {
            log.warn("Transfer code refused for challenge {} of customer {} on attempt {}",
                    confirmation.getId(), customerId, confirmation.getAttempts() + 1);
            confirmation.setAttempts(confirmation.getAttempts() + 1);
            confirmationRepository.save(confirmation);
            throw new TransferCodeRejectedException(TransferCodeRejectedException.INVALID,
                    "That code is not correct");
        }
        confirmation.setUsedAt(LocalDateTime.now());
        confirmationRepository.save(confirmation);
        log.info("Transfer code accepted for challenge {} of customer {}", confirmation.getId(), customerId);
    }

    private void sendCode(CustomerDto customer, String code, BigDecimal amount) {
        try {
            notificationClient.sendTransferCode(notificationToken, new TransferCodeEmailDto(
                    customer.getEmail(), code, MoneyText.amount(amount) + " EGP", customer.getId()));
        } catch (RuntimeException failure) {
            log.error("The transfer code email could not be queued for customer {}", customer.getId(), failure);
            throw new TransferCodeNotSentException();
        }
    }

    private AccountDto accountOf(Long accountId) {
        ApiResponse<AccountDto> response = accountClient.getAccountById(accountId);
        AccountDto account = response == null ? null : response.getData();
        if (account == null) {
            throw new InvalidTransactionException("Account not found");
        }
        return account;
    }

    private AccountDto resolve(String accountNumber) {
        try {
            ApiResponse<AccountDto> response = accountClient.resolveDirectory(accountNumber);
            AccountDto account = response == null ? null : response.getData();
            if (account == null) {
                throw new InvalidTransactionException("No account matches that number");
            }
            return account;
        } catch (FeignException.NotFound notFound) {
            throw new InvalidTransactionException("No account matches that number");
        }
    }

    private CustomerDto customerOf(Long customerId) {
        ApiResponse<CustomerDto> response = customerClient.getCustomerById(customerId);
        CustomerDto customer = response == null ? null : response.getData();
        if (customer == null) {
            throw new InvalidTransactionException("The customer could not be read, so no code was sent");
        }
        return customer;
    }

    private Long requireCustomer() {
        Long customerId = CallerIdentity.customerId();
        if (customerId == null) {
            throw new InvalidTransactionException("A transfer code belongs to a customer");
        }
        return customerId;
    }

    private byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private String hash(String salt, String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest(code.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("SHA-256 is not available", missing);
        }
    }
}
