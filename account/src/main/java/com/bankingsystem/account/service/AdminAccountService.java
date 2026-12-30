package com.bankingsystem.account.service;

import java.math.BigDecimal;
import java.text.MessageFormat;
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
import com.bankingsystem.account.entity.AccountApplicationStatus;
import com.bankingsystem.account.exception.AccountNotFoundException;
import com.bankingsystem.account.exception.InvalidAccountOperationException;
import com.bankingsystem.account.helper.AccountMapper;
import com.bankingsystem.account.helper.CallerIdentity;
import com.bankingsystem.account.repository.AccountApplicationRepository;
import com.bankingsystem.account.repository.AccountRepository;
import com.bankingsystem.contract.ApiResponse;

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

    private static final String NOTIFICATION_FROZEN =
            "Hello {0}, your accounts have been frozen by the bank. Reason: {1}. Contact us to resolve it.";
    private static final String NOTIFICATION_REACTIVATED =
            "Hello {0}, your accounts are active again.";

    private final AccountRepository accountRepository;
    private final AccountApplicationRepository applicationRepository;
    private final AccountMapper accountMapper;
    private final AccountAuditTrail accountAuditTrail;
    private final CustomerClient customerClient;
    private final NotificationClient notificationClient;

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
        return setCustomerAccountsActive(customerId, false, reason, "ACCOUNTS_FROZEN",
                "Froze every account of customer ", "accounts_frozen");
    }

    @Transactional
    public List<AccountDto> reactivateCustomerAccounts(Long customerId, String reason) {
        CallerIdentity.requireBankWork();
        return setCustomerAccountsActive(customerId, true, reason, "ACCOUNTS_REACTIVATED",
                "Reactivated every account of customer ", "accounts_reactivated");
    }

    @Transactional(readOnly = true)
    public AccountSummaryDto summary() {
        CallerIdentity.requireBankWork();
        List<Account> accounts = accountRepository.findAll();
        BigDecimal totalBalance = accounts.stream()
                .map(Account::getBalance)
                .filter(balance -> balance != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long pending = applicationRepository.countByStatusIn(List.of(
                AccountApplicationStatus.SUBMITTED, AccountApplicationStatus.IN_REVIEW));
        return AccountSummaryDto.builder()
                .totalAccounts(accounts.size())
                .totalBalance(totalBalance)
                .pendingOpenings(pending)
                .build();
    }

    private List<AccountDto> setCustomerAccountsActive(Long customerId, boolean active, String reason,
            String action, String detailsPrefix, String detailsCode) {
        if (reason == null || reason.isBlank()) {
            throw new InvalidAccountOperationException("A reason is required");
        }
        List<Account> accounts = accountRepository.findByCustomerId(customerId);
        if (accounts.isEmpty()) {
            throw new AccountNotFoundException("Customer " + customerId + " has no accounts");
        }
        for (Account account : accounts) {
            account.setActive(active);
            account.setDeactivatedBy(active ? null : AccountService.BANK_DEACTIVATION);
            accountRepository.save(account);
            accountAuditTrail.record(account.getId(), customerId, action,
                    detailsPrefix + account.getAccountNumber(), detailsCode, account.getAccountNumber(), reason);
        }
        notifyCustomer(customerId,
                active ? "Your accounts are active again" : "Your accounts are frozen",
                MessageFormat.format(active ? NOTIFICATION_REACTIVATED : NOTIFICATION_FROZEN,
                        customerName(customerId), reason),
                active ? "ACCOUNT_REACTIVATED" : "ACCOUNT_FROZEN",
                // The reason is the operator's own words: it is passed as it was typed and printed
                // as written, in either language.
                java.util.Map.of("reason", reason));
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
        notifyCustomer(customerId, title, message, "ACCOUNT", java.util.Map.of());
    }

    private void notifyCustomer(Long customerId, String title, String message, String type,
            java.util.Map<String, String> facts) {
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
                    .type(type)
                    .params(facts)
                    .build());
        } catch (Exception e) {
            log.warn("Notification for customer {} could not be sent", customerId, e);
        }
    }
}
