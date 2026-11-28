package com.bankingsystem.bankaccount.service;

import com.bankingsystem.bankaccount.client.CustomerClient;
import com.bankingsystem.bankaccount.client.NotificationClient;
import com.bankingsystem.bankaccount.dto.BankAccountDto;
import com.bankingsystem.bankaccount.dto.CreateBankAccountDto;
import com.bankingsystem.bankaccount.dto.CreateNotificationDto;
import com.bankingsystem.bankaccount.dto.CustomerDto;
import com.bankingsystem.bankaccount.entity.AccountType;
import com.bankingsystem.bankaccount.entity.BankAccount;
import com.bankingsystem.bankaccount.exception.BankAccountAlreadyExistsException;
import com.bankingsystem.bankaccount.exception.BankAccountNotFoundException;
import com.bankingsystem.bankaccount.exception.ForbiddenOperationException;
import com.bankingsystem.bankaccount.exception.InsufficientBalanceException;
import com.bankingsystem.bankaccount.exception.InvalidBankAccountOperationException;
import com.bankingsystem.bankaccount.helper.ApiResponse;
import com.bankingsystem.bankaccount.helper.BankAccountMapper;
import com.bankingsystem.bankaccount.helper.CallerIdentity;
import com.bankingsystem.bankaccount.repository.BankAccountRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.MessageFormat;
import java.time.Year;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BankAccountService {

    private static final String NOTIFICATION_ACCOUNT_CREATED =
            "Hello {0}, your account has been successfully created. Enjoy our services!\n\nYour Bank Account Number: {1}\nYour Balance: {2}";
    private static final String NOTIFICATION_ACCOUNT_UPDATED =
            "Hello {0}, your bank account with number {1} has been updated successfully.";
    private static final String NOTIFICATION_ACCOUNT_CLOSED =
            "Hello {0}, your bank account with number {1} has been successfully closed.\n\nThank you for using our services.";
    private static final String NOTIFICATION_ACCOUNT_STATUS =
            "Hello {0}, your bank account with number {1} has been {2} successfully.";

    private final BankAccountRepo bankAccountRepo;
    private final BankAccountMapper bankAccountMapper;
    private final CustomerClient customerClient;
    private final NotificationClient notificationClient;

    @Transactional
    public BankAccountDto createAccount(CreateBankAccountDto dto) {
        if (dto.getBalance().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidBankAccountOperationException("Initial balance cannot be negative");
        }
        if (dto.getCustomerId() == null || dto.getCustomerId() <= 0) {
            throw new InvalidBankAccountOperationException("Invalid customer ID");
        }
        CallerIdentity.requireOwnership(dto.getCustomerId());

        Optional<BankAccount> existingAccount = bankAccountRepo.findByCustomerIdAndAccountType(
                dto.getCustomerId(), dto.getAccountType());
        if (existingAccount.isPresent()) {
            throw new BankAccountAlreadyExistsException("Customer already has a " + dto.getAccountType() + " account.");
        }

        CustomerDto customer = getCustomerOrThrow(dto.getCustomerId());

        BankAccount bankAccount = bankAccountMapper.toEntity(dto);
        bankAccount.setActive(true);
        bankAccount.setAccountNumber(generateAccountNumber());

        BankAccount savedAccount = bankAccountRepo.saveAndFlush(bankAccount);

        notify(customer, "Welcome to Our Platform!", MessageFormat.format(
                NOTIFICATION_ACCOUNT_CREATED,
                customer.getUsername(),
                savedAccount.getAccountNumber(),
                savedAccount.getBalance()));

        return bankAccountMapper.toDto(savedAccount);
    }

    @Transactional(readOnly = true)
    public List<BankAccountDto> getAllAccounts() {
        if (!CallerIdentity.isAdmin()) {
            throw new ForbiddenOperationException("Only administrators can list all accounts");
        }
        return bankAccountRepo.findAll().stream().map(bankAccountMapper::toDto).toList();
    }

    @Transactional(readOnly = true)
    public BankAccountDto getAccountById(Long id) {
        BankAccount account = findOrThrow(id);
        CallerIdentity.requireOwnership(account.getCustomerId());
        return bankAccountMapper.toDto(account);
    }

    @Transactional
    public void deleteAccount(Long id) {
        BankAccount bankAccount = findOrThrow(id);
        CallerIdentity.requireOwnership(bankAccount.getCustomerId());
        if (bankAccount.getBalance() != null && bankAccount.getBalance().compareTo(BigDecimal.ZERO) != 0) {
            throw new InvalidBankAccountOperationException("Account balance must be zero before closing the account");
        }
        CustomerDto customer = getCustomerOrThrow(bankAccount.getCustomerId());

        notify(customer, "Bank Account Closure Notice", MessageFormat.format(
                NOTIFICATION_ACCOUNT_CLOSED, customer.getUsername(), bankAccount.getAccountNumber()));

        bankAccountRepo.deleteById(id);
    }

    @Transactional
    public BankAccountDto updateAccount(Long id, BankAccountDto dto) {
        BankAccount existingAccount = findOrThrow(id);
        CallerIdentity.requireOwnership(existingAccount.getCustomerId());

        if (dto.getAccountType() != null) {
            existingAccount.setAccountType(dto.getAccountType());
        }
        BankAccount updatedAccount = bankAccountRepo.save(existingAccount);

        CustomerDto customer = getCustomerOrThrow(existingAccount.getCustomerId());
        notify(customer, "Bank Account Update Notice", MessageFormat.format(
                NOTIFICATION_ACCOUNT_UPDATED, customer.getUsername(), existingAccount.getAccountNumber()));

        return bankAccountMapper.toDto(updatedAccount);
    }

    @Transactional(readOnly = true)
    public List<BankAccountDto> getAccountsByCustomerId(Long customerId) {
        if (customerId == null || customerId <= 0) {
            throw new InvalidBankAccountOperationException("Invalid customer ID");
        }
        CallerIdentity.requireOwnership(customerId);
        return bankAccountRepo.findByCustomerId(customerId).stream().map(bankAccountMapper::toDto).toList();
    }

    @Transactional(readOnly = true)
    public BankAccountDto resolveAccount(String accountNumber) {
        if (accountNumber == null || accountNumber.trim().isEmpty()) {
            throw new InvalidBankAccountOperationException("Account number cannot be null or empty");
        }
        BankAccount account = bankAccountRepo.findByAccountNumber(accountNumber.trim()).stream()
                .findFirst()
                .orElseThrow(() -> new BankAccountNotFoundException("No account matches that number"));
        return BankAccountDto.builder()
                .id(account.getId())
                .accountNumber(account.getAccountNumber())
                .active(account.isActive())
                .build();
    }

    @Transactional(readOnly = true)
    public List<BankAccountDto> getAccountsByAccountNumber(String accountNumber) {
        if (accountNumber == null || accountNumber.trim().isEmpty()) {
            throw new InvalidBankAccountOperationException("Account number cannot be null or empty");
        }
        return bankAccountRepo.findByAccountNumber(accountNumber).stream()
                .peek(a -> CallerIdentity.requireOwnership(a.getCustomerId()))
                .map(bankAccountMapper::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BankAccountDto> getAccountsByAccountType(String accountType) {
        if (!CallerIdentity.isAdmin()) {
            throw new ForbiddenOperationException("Only administrators can search accounts by type");
        }
        try {
            AccountType type = AccountType.valueOf(accountType.toUpperCase());
            return bankAccountRepo.findByAccountType(type).stream().map(bankAccountMapper::toDto).toList();
        } catch (IllegalArgumentException e) {
            throw new InvalidBankAccountOperationException("Invalid account type: " + accountType);
        }
    }

    @Transactional
    public BankAccountDto debit(Long id, BigDecimal amount) {
        validateAmount(amount);
        BankAccount account = findOrThrow(id);
        CallerIdentity.requireOwnership(account.getCustomerId());
        if (!account.isActive()) {
            throw new InvalidBankAccountOperationException("Account is not active");
        }
        if (account.getBalance().compareTo(amount) < 0) {
            throw new InsufficientBalanceException("Insufficient balance");
        }
        int updated = bankAccountRepo.debit(id, amount);
        if (updated == 0) {
            throw new InsufficientBalanceException("Insufficient balance");
        }
        return bankAccountMapper.toDto(findOrThrow(id));
    }

    @Transactional
    public BankAccountDto credit(Long id, BigDecimal amount) {
        validateAmount(amount);
        BankAccount account = findOrThrow(id);
        if (!account.isActive()) {
            throw new InvalidBankAccountOperationException("Account is not active");
        }
        int updated = bankAccountRepo.credit(id, amount);
        if (updated == 0) {
            throw new InvalidBankAccountOperationException("Account is not active");
        }
        return bankAccountMapper.toDto(findOrThrow(id));
    }

    @Transactional
    public BankAccountDto activateAccount(Long id) {
        BankAccount bankAccount = findOrThrow(id);
        CallerIdentity.requireOwnership(bankAccount.getCustomerId());
        bankAccount.setActive(true);
        BankAccount updatedAccount = bankAccountRepo.save(bankAccount);
        sendAccountStatusNotification(updatedAccount, true);
        return bankAccountMapper.toDto(updatedAccount);
    }

    @Transactional
    public BankAccountDto deactivateAccount(Long id) {
        BankAccount bankAccount = findOrThrow(id);
        CallerIdentity.requireOwnership(bankAccount.getCustomerId());
        bankAccount.setActive(false);
        BankAccount updatedAccount = bankAccountRepo.save(bankAccount);
        sendAccountStatusNotification(updatedAccount, false);
        return bankAccountMapper.toDto(updatedAccount);
    }

    private void validateAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidBankAccountOperationException("Amount must be positive");
        }
    }

    private BankAccount findOrThrow(Long id) {
        return bankAccountRepo.findById(id)
                .orElseThrow(() -> new BankAccountNotFoundException("Bank account not found with id: " + id));
    }

    private CustomerDto getCustomerOrThrow(Long customerId) {
        ApiResponse<CustomerDto> customerResponse = customerClient.getCustomerById(customerId);
        if (customerResponse == null) {
            throw new RuntimeException("Customer service is unavailable");
        }
        if (!customerResponse.isSuccess() || customerResponse.getData() == null) {
            throw new BankAccountNotFoundException("Customer not found with id: " + customerId);
        }
        return customerResponse.getData();
    }

    private void notify(CustomerDto customer, String title, String message) {
        try {
            notificationClient.createNotification(CreateNotificationDto.builder()
                    .customerId(customer.getId())
                    .customerEmail(customer.getEmail())
                    .title(title)
                    .type("ACCOUNT")
                    .message(message)
                    .build());
        } catch (Exception e) {
            log.error("Failed to send notification for customer id {}", customer.getId(), e);
        }
    }

    private void sendAccountStatusNotification(BankAccount account, boolean activated) {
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

    private String generateAccountNumber() {
        String year = String.valueOf(Year.now());
        for (int attempts = 0; attempts < 10; attempts++) {
            String random = UUID.randomUUID().toString().replaceAll("-", "").substring(0, 8);
            String accountNumber = year + random;
            if (!bankAccountRepo.existsByAccountNumber(accountNumber)) {
                return accountNumber;
            }
        }
        throw new RuntimeException("Failed to generate unique account number after multiple attempts");
    }
}
