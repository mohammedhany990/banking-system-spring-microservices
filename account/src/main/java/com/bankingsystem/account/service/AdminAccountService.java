package com.bankingsystem.account.service;

import java.math.BigDecimal;
import java.text.MessageFormat;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.account.client.CustomerClient;
import com.bankingsystem.account.client.NotificationClient;
import com.bankingsystem.account.dto.AccountDto;
import com.bankingsystem.account.dto.AccountSummaryDto;
import com.bankingsystem.account.dto.CreateNotificationDto;
import com.bankingsystem.account.dto.CustomerDto;
import com.bankingsystem.account.entity.Account;
import com.bankingsystem.account.entity.AccountOpeningStatus;
import com.bankingsystem.account.exception.AccountNotFoundException;
import com.bankingsystem.account.exception.InvalidAccountOperationException;
import com.bankingsystem.account.helper.AccountMapper;
import com.bankingsystem.account.helper.CallerIdentity;
import com.bankingsystem.account.repository.AccountRepository;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The account side of the admin area: the queue of opening requests, the decision on each one,
 * and freezing or reactivating everything a customer holds. Every method starts by refusing a
 * caller whose verified token is not an administrator.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AdminAccountService {

    private static final String NOTIFICATION_APPROVED =
            "Hello {0}, your request for a {1} account has been approved. Your account number is {2} and it is ready to use.";
    private static final String NOTIFICATION_REJECTED =
            "Hello {0}, your request for a {1} account was not approved. Reason: {2}";
    private static final String NOTIFICATION_FROZEN =
            "Hello {0}, your accounts have been frozen by the bank. Reason: {1}. Contact us to resolve it.";
    private static final String NOTIFICATION_REACTIVATED =
            "Hello {0}, your accounts are active again.";

    private final AccountRepository accountRepository;
    private final AccountMapper accountMapper;
    private final AccountAuditTrail accountAuditTrail;
    private final CustomerClient customerClient;
    private final NotificationClient notificationClient;

    @Transactional(readOnly = true)
    public List<AccountDto> pendingOpenings() {
        CallerIdentity.requireBankWork();
        return accountRepository.findByOpeningStatusOrderByIdAsc(AccountOpeningStatus.PENDING_REVIEW).stream()
                .map(accountMapper::toDto)
                .toList();
    }

    @Transactional
    public AccountDto decideOpening(Long accountId, boolean approved, String reason) {
        CallerIdentity.requireBankWork();
        if (reason == null || reason.isBlank()) {
            throw new InvalidAccountOperationException("A reason is required for the decision");
        }
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException("Bank account not found with id: " + accountId));
        if (account.getOpeningStatus() != AccountOpeningStatus.PENDING_REVIEW) {
            throw new InvalidAccountOperationException("This account is not waiting for a decision");
        }
        AuthenticatedCaller caller = CallerContext.current();

        account.setOpeningStatus(approved ? AccountOpeningStatus.OPEN : AccountOpeningStatus.REJECTED);
        account.setActive(approved);
        account.setDecisionReason(reason.trim());
        account.setDecidedBy(caller == null ? "system" : caller.username());
        account.setDecidedAt(LocalDateTime.now());
        Account saved = accountRepository.save(account);

        accountAuditTrail.record(saved.getId(), saved.getCustomerId(),
                approved ? "ACCOUNT_OPENING_APPROVED" : "ACCOUNT_OPENING_REJECTED",
                (approved ? "Approved the opening of " : "Rejected the opening of ") + saved.getAccountNumber(),
                reason);

        notifyCustomer(saved.getCustomerId(), approved ? "Your account is ready" : "Your account request was declined",
                MessageFormat.format(approved ? NOTIFICATION_APPROVED : NOTIFICATION_REJECTED,
                        customerName(saved.getCustomerId()), saved.getAccountType(),
                        approved ? saved.getAccountNumber() : reason));

        return accountMapper.toDto(saved);
    }

    @Transactional(readOnly = true)
    public AccountDto byNumber(String accountNumber) {
        CallerIdentity.requireBankWork();
        if (accountNumber == null || accountNumber.isBlank()) {
            throw new InvalidAccountOperationException("An account number is required");
        }
        String wanted = accountNumber.trim();
        List<Account> found = accountRepository.findByAccountNumberOrLegacyAccountNumber(wanted, wanted);
        if (found.isEmpty()) {
            throw new AccountNotFoundException("No account matches that number");
        }
        return accountMapper.toDto(found.get(0));
    }

    @Transactional(readOnly = true)
    public List<AccountDto> accountsOfCustomer(Long customerId) {
        CallerIdentity.requireBankWork();
        return accountRepository.findByCustomerId(customerId).stream().map(accountMapper::toDto).toList();
    }

    @Transactional
    public List<AccountDto> freezeCustomerAccounts(Long customerId, String reason) {
        CallerIdentity.requireBankWork();
        return setCustomerAccountsActive(customerId, false, reason, "ACCOUNTS_FROZEN", "Froze every account of customer ");
    }

    @Transactional
    public List<AccountDto> reactivateCustomerAccounts(Long customerId, String reason) {
        CallerIdentity.requireBankWork();
        return setCustomerAccountsActive(customerId, true, reason, "ACCOUNTS_REACTIVATED", "Reactivated every account of customer ");
    }

    @Transactional(readOnly = true)
    public AccountSummaryDto summary() {
        CallerIdentity.requireBankWork();
        List<Account> accounts = accountRepository.findAll();
        BigDecimal totalBalance = accounts.stream()
                .map(Account::getBalance)
                .filter(balance -> balance != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long pending = accounts.stream()
                .filter(account -> account.getOpeningStatus() == AccountOpeningStatus.PENDING_REVIEW)
                .count();
        return AccountSummaryDto.builder()
                .totalAccounts(accounts.size())
                .totalBalance(totalBalance)
                .pendingOpenings(pending)
                .build();
    }

    private List<AccountDto> setCustomerAccountsActive(Long customerId, boolean active, String reason,
            String action, String detailsPrefix) {
        if (reason == null || reason.isBlank()) {
            throw new InvalidAccountOperationException("A reason is required");
        }
        List<Account> accounts = accountRepository.findByCustomerId(customerId);
        if (accounts.isEmpty()) {
            throw new AccountNotFoundException("Customer " + customerId + " has no accounts");
        }
        for (Account account : accounts) {
            account.setActive(active);
            accountRepository.save(account);
            accountAuditTrail.record(account.getId(), customerId, action,
                    detailsPrefix + account.getAccountNumber(), reason);
        }
        notifyCustomer(customerId,
                active ? "Your accounts are active again" : "Your accounts are frozen",
                MessageFormat.format(active ? NOTIFICATION_REACTIVATED : NOTIFICATION_FROZEN,
                        customerName(customerId), reason));
        return accounts.stream().map(accountMapper::toDto).toList();
    }

    private String customerName(Long customerId) {
        try {
            ApiResponse<CustomerDto> response = customerClient.getCustomerById(customerId);
            if (response != null && response.isSuccess() && response.getData() != null) {
                return response.getData().getUsername();
            }
        } catch (Exception e) {
            log.warn("Customer {} could not be read for a notification", customerId, e);
        }
        return "customer";
    }

    private void notifyCustomer(Long customerId, String title, String message) {
        try {
            ApiResponse<CustomerDto> response = customerClient.getCustomerById(customerId);
            if (response == null || !response.isSuccess() || response.getData() == null) {
                return;
            }
            notificationClient.createNotification(CreateNotificationDto.builder()
                    .customerId(customerId)
                    .customerEmail(response.getData().getEmail())
                    .title(title)
                    .message(message)
                    .type("ACCOUNT")
                    .build());
        } catch (Exception e) {
            log.warn("Notification for customer {} could not be sent", customerId, e);
        }
    }
}
