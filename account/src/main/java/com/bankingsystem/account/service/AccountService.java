package com.bankingsystem.account.service;

import com.bankingsystem.account.client.CustomerClient;
import com.bankingsystem.account.client.NotificationClient;
import com.bankingsystem.account.dto.AccountDto;
import com.bankingsystem.account.dto.AccountResolutionDto;
import com.bankingsystem.account.dto.CreateNotificationDto;
import com.bankingsystem.account.dto.CustomerDto;
import com.bankingsystem.account.entity.AccountOpeningStatus;
import com.bankingsystem.account.entity.AccountType;
import com.bankingsystem.account.entity.Account;
import com.bankingsystem.account.exception.AccountNotFoundException;
import com.bankingsystem.account.exception.AuthenticationRequiredException;
import com.bankingsystem.account.exception.ForbiddenOperationException;
import com.bankingsystem.account.exception.InsufficientBalanceException;
import com.bankingsystem.account.exception.InvalidAccountOperationException;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.account.helper.AccountMasks;
import com.bankingsystem.account.helper.AccountMapper;
import com.bankingsystem.account.helper.CallerIdentity;
import com.bankingsystem.account.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.MessageFormat;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountService {

    static final String BANK_DEACTIVATION = "BANK";

    static final String CUSTOMER_DEACTIVATION = "CUSTOMER";

    private static final String NOTIFICATION_ACCOUNT_CREATED =
            "Hello {0}, your account has been successfully created. Enjoy our services!\n\nYour Bank Account Number: {1}\nYour Balance: {2}";
    private static final String NOTIFICATION_ACCOUNT_UPDATED =
            "Hello {0}, your bank account with number {1} has been updated successfully.";
    private static final String NOTIFICATION_ACCOUNT_CLOSED =
            "Hello {0}, your bank account with number {1} has been successfully closed.\n\nThank you for using our services.";
    private static final String NOTIFICATION_ACCOUNT_STATUS =
            "Hello {0}, your bank account with number {1} has been {2} successfully.";

    private final AccountRepository bankAccountRepository;
    private final AccountLookupRateLimiter accountLookupRateLimiter;
    private final AccountMapper bankAccountMapper;
    private final CustomerClient customerClient;
    private final NotificationClient notificationClient;

    @Transactional(readOnly = true)
    public List<AccountDto> getAllAccounts() {
        if (!CallerIdentity.isAdmin()) {
            throw new ForbiddenOperationException("Only administrators can list all accounts");
        }
        return bankAccountRepository.findAll().stream().map(bankAccountMapper::toDto).toList();
    }

    @Transactional(readOnly = true)
    public AccountDto getAccountById(Long id) {
        Account account = findOrThrow(id);
        CallerIdentity.requireOwnership(account.getCustomerId());
        return bankAccountMapper.toDto(account);
    }

    @Transactional
    public void deleteAccount(Long id) {
        Account bankAccount = findOrThrow(id);
        CallerIdentity.requireOwnership(bankAccount.getCustomerId());
        if (bankAccount.getBalance() != null && bankAccount.getBalance().compareTo(BigDecimal.ZERO) != 0) {
            throw new InvalidAccountOperationException("Account balance must be zero before closing the account");
        }
        CustomerDto customer = getCustomerOrThrow(bankAccount.getCustomerId());

        notify(customer, "Bank Account Closure Notice", MessageFormat.format(
                NOTIFICATION_ACCOUNT_CLOSED, customer.getUsername(), bankAccount.getAccountNumber()));

        bankAccountRepository.deleteById(id);
    }

    @Transactional
    public AccountDto updateAccount(Long id, AccountDto dto) {
        Account existingAccount = findOrThrow(id);
        CallerIdentity.requireOwnership(existingAccount.getCustomerId());

        if (dto.getAccountType() != null && dto.getAccountType() != existingAccount.getAccountType()) {
            throw new InvalidAccountOperationException(
                    "The type of an account is set when it is opened. Ask the bank for the account you need");
        }
        Account updatedAccount = bankAccountRepository.save(existingAccount);

        CustomerDto customer = getCustomerOrThrow(existingAccount.getCustomerId());
        notify(customer, "Bank Account Update Notice", MessageFormat.format(
                NOTIFICATION_ACCOUNT_UPDATED, customer.getUsername(), existingAccount.getAccountNumber()));

        return bankAccountMapper.toDto(updatedAccount);
    }

    @Transactional(readOnly = true)
    public List<AccountDto> getAccountsByCustomerId(Long customerId) {
        if (customerId == null || customerId <= 0) {
            throw new InvalidAccountOperationException("Invalid customer ID");
        }
        CallerIdentity.requireOwnership(customerId);
        return bankAccountRepository.findByCustomerId(customerId).stream().map(bankAccountMapper::toDto).toList();
    }

    /**
     * What a signed-in payer sees when they type an account number: enough to check they are
     * paying the right person, and nothing they could take away. Signed out there is nobody to
     * show it to, and one caller asking for many numbers in a row is refused.
     */
    @Transactional(readOnly = true)
    public AccountResolutionDto resolveAccount(String accountNumber) {
        accountLookupRateLimiter.check(signedInCaller());
        Account account = findByNumberOrThrow(accountNumber);
        return AccountResolutionDto.builder()
                .maskedName(maskedHolderName(account.getCustomerId()))
                .lastFour(AccountMasks.lastFour(account.getAccountNumber()))
                .active(account.isActive())
                .build();
    }

    /** Whose account this is, for the bank's own work. The customer-facing lookup does not say. */
    @Transactional(readOnly = true)
    public Long customerOf(Long id) {
        return findOrThrow(id).getCustomerId();
    }

    /**
     * The same lookup for the bank's own services, which need the account itself to move money
     * into it. The controller lets only a caller holding the internal secret in.
     */
    @Transactional(readOnly = true)
    public AccountDto resolveAccountForInternalUse(String accountNumber) {
        return bankAccountMapper.toDto(findByNumberOrThrow(accountNumber));
    }

    @Transactional(readOnly = true)
    public List<AccountDto> getAccountsByAccountNumber(String accountNumber) {
        if (accountNumber == null || accountNumber.trim().isEmpty()) {
            throw new InvalidAccountOperationException("Account number cannot be null or empty");
        }
        return bankAccountRepository.findByAccountNumber(accountNumber).stream()
                .peek(a -> CallerIdentity.requireOwnership(a.getCustomerId()))
                .map(bankAccountMapper::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AccountDto> getAccountsByAccountType(String accountType) {
        if (!CallerIdentity.isAdmin()) {
            throw new ForbiddenOperationException("Only administrators can search accounts by type");
        }
        try {
            AccountType type = AccountType.valueOf(accountType.toUpperCase());
            return bankAccountRepository.findByAccountType(type).stream().map(bankAccountMapper::toDto).toList();
        } catch (IllegalArgumentException e) {
            throw new InvalidAccountOperationException("Invalid account type: " + accountType);
        }
    }

    @Transactional
    public AccountDto debit(Long id, BigDecimal amount) {
        validateAmount(amount);
        Account account = findOrThrow(id);
        CallerIdentity.requireOwnership(account.getCustomerId());
        requireOpenForMoney(account);
        if (account.getBalance().compareTo(amount) < 0) {
            throw new InsufficientBalanceException("Insufficient balance");
        }
        int updated = bankAccountRepository.debit(id, amount);
        if (updated == 0) {
            throw whyMoneyCannotMove(findOrThrow(id));
        }
        return bankAccountMapper.toDto(findOrThrow(id));
    }

    @Transactional
    public AccountDto credit(Long id, BigDecimal amount) {
        validateAmount(amount);
        Account account = findOrThrow(id);
        // A customer does not create money, not even in their own account: money comes into an
        // account from the bank's own flows, which arrive through creditAsBank. Only the bank, or
        // an administrator acting as the bank, credits an account directly.
        if (!CallerIdentity.isAdmin() && !CallerIdentity.isService()) {
            throw new ForbiddenOperationException("Only the bank credits an account");
        }
        return applyCredit(account, amount);
    }

    /**
     * The receiving side of a transfer. The customer's own authorisation happened in the service
     * that moved the money, and the receiving account belongs to someone else by design, so this
     * one is reachable only with the bank's own credential.
     */
    @Transactional
    public AccountDto creditAsBank(Long id, BigDecimal amount) {
        validateAmount(amount);
        Account account = findOrThrow(id);
        return applyCredit(account, amount);
    }

    private AccountDto applyCredit(Account account, BigDecimal amount) {
        requireOpenForMoney(account);
        int updated = bankAccountRepository.credit(account.getId(), amount);
        if (updated == 0) {
            throw whyMoneyCannotMove(findOrThrow(account.getId()));
        }
        return bankAccountMapper.toDto(findOrThrow(account.getId()));
    }

    /**
     * An account that is still being opened takes no money and pays none out. Leaving the state
     * there while the account works would be a label, not a decision.
     */
    private void requireOpenForMoney(Account account) {
        if (account.getOpeningStatus() != AccountOpeningStatus.OPEN) {
            throw new InvalidAccountOperationException(
                    "This account is still being opened, so it cannot move money yet");
        }
        if (!account.isActive()) {
            throw new InvalidAccountOperationException("Account is not active");
        }
    }

    /** Why the update changed no row: the balance was enough, so something else refused. */
    private RuntimeException whyMoneyCannotMove(Account current) {
        if (current.getOpeningStatus() != AccountOpeningStatus.OPEN) {
            return new InvalidAccountOperationException(
                    "This account is still being opened, so it cannot move money yet");
        }
        if (!current.isActive()) {
            return new InvalidAccountOperationException("Account is not active");
        }
        return new InsufficientBalanceException("Insufficient balance");
    }

    @Transactional
    public AccountDto activateAccount(Long id) {
        Account bankAccount = findOrThrow(id);
        CallerIdentity.requireOwnership(bankAccount.getCustomerId());
        if (BANK_DEACTIVATION.equals(bankAccount.getDeactivatedBy())) {
            throw new ForbiddenOperationException(
                    "The bank has frozen this account. Contact the bank to have it reopened");
        }
        bankAccount.setActive(true);
        bankAccount.setDeactivatedBy(null);
        Account updatedAccount = bankAccountRepository.save(bankAccount);
        sendAccountStatusNotification(updatedAccount, true);
        return bankAccountMapper.toDto(updatedAccount);
    }

    @Transactional
    public AccountDto deactivateAccount(Long id) {
        Account bankAccount = findOrThrow(id);
        CallerIdentity.requireOwnership(bankAccount.getCustomerId());
        bankAccount.setActive(false);
        if (!BANK_DEACTIVATION.equals(bankAccount.getDeactivatedBy())) {
            bankAccount.setDeactivatedBy(CUSTOMER_DEACTIVATION);
        }
        Account updatedAccount = bankAccountRepository.save(bankAccount);
        sendAccountStatusNotification(updatedAccount, false);
        return bankAccountMapper.toDto(updatedAccount);
    }

    private void validateAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidAccountOperationException("Amount must be positive");
        }
    }

    private Account findByNumberOrThrow(String accountNumber) {
        if (accountNumber == null || accountNumber.trim().isEmpty()) {
            throw new InvalidAccountOperationException("Account number cannot be null or empty");
        }
        String trimmed = accountNumber.trim();
        return bankAccountRepository.findByAccountNumberOrLegacyAccountNumber(trimmed, trimmed).stream()
                .findFirst()
                .orElseThrow(() -> new AccountNotFoundException("No account matches that number"));
    }

    /** Who is asking. The name is what the ceiling counts against; no name means nobody is signed in. */
    private String signedInCaller() {
        String username = CallerIdentity.username();
        if (username == null || username.isBlank()) {
            throw new AuthenticationRequiredException("Sign in to look up an account number");
        }
        return username;
    }

    /**
     * The holder's name, masked. The customer service is the only place that knows it; when it
     * cannot be reached the payer still gets the last four digits rather than a failed lookup.
     */
    private String maskedHolderName(Long customerId) {
        if (customerId == null) {
            return null;
        }
        try {
            CustomerDto customer = getCustomerOrThrow(customerId);
            return AccountMasks.name(customer.getFirstName(), customer.getLastName());
        } catch (Exception e) {
            log.warn("Could not read the holder of account customer {} for a lookup: {}", customerId, e.getMessage());
            return null;
        }
    }

    private Account findOrThrow(Long id) {
        return bankAccountRepository.findById(id)
                .orElseThrow(() -> new AccountNotFoundException("Bank account not found with id: " + id));
    }

    private CustomerDto getCustomerOrThrow(Long customerId) {
        ApiResponse<CustomerDto> customerResponse = customerClient.getCustomerById(customerId);
        if (customerResponse == null) {
            throw new RuntimeException("Customer service is unavailable");
        }
        if (!customerResponse.isSuccess() || customerResponse.getData() == null) {
            throw new AccountNotFoundException("Customer not found with id: " + customerId);
        }
        return customerResponse.getData();
    }

    private void notify(CustomerDto customer, String title, String message) {
        notify(customer, title, message, null, null);
    }

    /**
     * @param template the bank's message this is, when it is one of the messages the bank writes in
     *                 both languages, so the email reads the way that message reads
     * @param params   the facts that message needs: the name, the account number, the balance
     */
    private void notify(CustomerDto customer, String title, String message, String template,
            java.util.Map<String, String> params) {
        try {
            notificationClient.createNotification(CreateNotificationDto.builder()
                    .customerId(customer.getId())
                    .customerEmail(customer.getEmail())
                    .title(title)
                    .type("ACCOUNT")
                    .message(message)
                    .template(template)
                    .params(params)
                    .build());
        } catch (Exception e) {
            log.error("Failed to send notification for customer id {}", customer.getId(), e);
        }
    }

    private void sendAccountStatusNotification(Account account, boolean activated) {
        try {
            CustomerDto customer = getCustomerOrThrow(account.getCustomerId());
            String status = activated ? "activated" : "deactivated";
            String title = "Bank Account " + (activated ? "Activation" : "Deactivation") + " Notice";
            notify(customer, title, MessageFormat.format(
                    NOTIFICATION_ACCOUNT_STATUS, customer.getUsername(), account.getAccountNumber(), status));
        } catch (Exception e) {
            log.error("Failed to send account status notification for account id {}", account.getId(), e);
        }
    }

}
