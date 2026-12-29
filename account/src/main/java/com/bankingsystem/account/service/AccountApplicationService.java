package com.bankingsystem.account.service;

import java.math.BigDecimal;
import java.text.MessageFormat;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.account.client.CustomerClient;
import com.bankingsystem.account.client.NotificationClient;
import com.bankingsystem.account.dto.AccountApplicationDto;
import com.bankingsystem.account.dto.AccountApplicationRequest;
import com.bankingsystem.account.dto.AccountDto;
import com.bankingsystem.account.dto.CreateNotificationDto;
import com.bankingsystem.account.dto.CustomerDto;
import com.bankingsystem.account.entity.Account;
import com.bankingsystem.account.entity.AccountApplication;
import com.bankingsystem.account.entity.AccountApplicationStatus;
import com.bankingsystem.account.entity.AccountOpeningStatus;
import com.bankingsystem.account.exception.AccountAlreadyExistsException;
import com.bankingsystem.account.exception.AccountApplicationAlreadyOpenException;
import com.bankingsystem.account.exception.AccountApplicationInvalidException;
import com.bankingsystem.account.exception.AccountApplicationNotApprovedException;
import com.bankingsystem.account.exception.AccountApplicationReasonRequiredException;
import com.bankingsystem.account.exception.AccountApplicationStateException;
import com.bankingsystem.account.exception.AccountNotFoundException;
import com.bankingsystem.account.exception.ForbiddenOperationException;
import com.bankingsystem.account.helper.AccountMapper;
import com.bankingsystem.account.helper.CallerIdentity;
import com.bankingsystem.account.repository.AccountApplicationRepository;
import com.bankingsystem.account.repository.AccountRepository;
import com.bankingsystem.contract.ApiResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountApplicationService {

    private static final List<AccountApplicationStatus> WAITING = List.of(
            AccountApplicationStatus.SUBMITTED, AccountApplicationStatus.IN_REVIEW);

    private static final String NOTIFICATION_SUBMITTED =
            "Hello {0}, we received your application for a {1} account. A member of the bank reviews it and you will be told the decision here.";
    private static final String NOTIFICATION_APPROVED =
            "Hello {0}, your application for a {1} account has been approved. Your account number is {2} and it is ready to use.";
    private static final String NOTIFICATION_REJECTED =
            "Hello {0}, your application for a {1} account was not approved. Reason: {2}";

    private final AccountApplicationRepository applicationRepository;
    private final AccountRepository accountRepository;
    private final AccountNumberAllocator accountNumberAllocator;
    private final AccountNumberGenerator accountNumberGenerator;
    private final AccountMapper accountMapper;
    private final AccountAuditTrail accountAuditTrail;
    private final CustomerClient customerClient;
    private final NotificationClient notificationClient;

    @Transactional
    public AccountApplicationDto submit(AccountApplicationRequest request) {
        Long customerId = CallerIdentity.customerId();
        if (customerId == null) {
            throw new ForbiddenOperationException("An account application is signed by the customer who makes it");
        }
        validateApplicant(request);
        if (accountRepository.existsByCustomerIdAndAccountType(customerId, request.getAccountType())) {
            throw new AccountAlreadyExistsException(
                    "You already hold a " + request.getAccountType() + " account.");
        }
        if (applicationRepository.existsByCustomerIdAndAccountTypeAndStatusIn(customerId, request.getAccountType(),
                WAITING)) {
            throw new AccountApplicationAlreadyOpenException(
                    "An application for this account type is already with the bank.");
        }

        AccountApplication application = AccountApplication.builder()
                .customerId(customerId)
                .fullName(request.getFullName().trim())
                .nationalId(request.getNationalId())
                .dateOfBirth(request.getDateOfBirth())
                .address(request.getAddress().trim())
                .city(text(request.getCity()))
                .contactPhone(request.getContactPhone().trim())
                .contactEmail(text(request.getContactEmail()))
                .accountType(request.getAccountType())
                .status(AccountApplicationStatus.SUBMITTED)
                .submittedAt(Instant.now())
                .build();
        AccountApplication saved = applicationRepository.saveAndFlush(application);

        accountAuditTrail.record(null, customerId, "ACCOUNT_APPLICATION_SUBMITTED",
                "Applied for a " + saved.getAccountType() + " account",
                "account_application_submitted", saved.getAccountType().name(), null);
        notifyCustomer(customerId, "Application received", MessageFormat.format(NOTIFICATION_SUBMITTED,
                saved.getFullName(), saved.getAccountType()), "APPLICATION_RECEIVED",
                java.util.Map.of("accountType", saved.getAccountType().name()));

        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<AccountApplicationDto> mine() {
        Long customerId = CallerIdentity.customerId();
        if (customerId == null) {
            throw new ForbiddenOperationException("An account application belongs to the customer who signed it");
        }
        return applicationRepository.findByCustomerIdOrderByIdDesc(customerId).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<AccountApplicationDto> queue(String status) {
        CallerIdentity.requireAdmin();
        List<AccountApplication> found = status == null || status.isBlank()
                ? applicationRepository.findByStatusInOrderBySubmittedAtAsc(WAITING)
                : applicationRepository.findByStatusOrderBySubmittedAtAsc(parseStatus(status));
        return found.stream().map(this::toDto).toList();
    }

    @Transactional
    public AccountApplicationDto startReview(Long applicationId) {
        CallerIdentity.requireAdmin();
        AccountApplication application = lockOrThrow(applicationId);
        if (application.getStatus() != AccountApplicationStatus.SUBMITTED) {
            throw new AccountApplicationStateException("This application is not waiting to be reviewed");
        }
        application.setStatus(AccountApplicationStatus.IN_REVIEW);
        application.setReviewedBy(operator());
        application.setReviewStartedAt(Instant.now());
        AccountApplication saved = applicationRepository.saveAndFlush(application);

        accountAuditTrail.record(null, saved.getCustomerId(), "ACCOUNT_APPLICATION_REVIEW_STARTED",
                "Started reviewing the " + saved.getAccountType() + " account application",
                "account_application_review_started", saved.getAccountType().name(), null);

        return toDto(saved);
    }

    @Transactional
    public AccountApplicationDto decide(Long applicationId, boolean approved, String reason) {
        CallerIdentity.requireAdmin();
        String note = text(reason);
        if (!approved && note == null) {
            throw new AccountApplicationReasonRequiredException(
                    "A rejection is told to the customer, so it needs a written reason");
        }

        AccountApplication application = lockOrThrow(applicationId);
        if (application.getStatus() != AccountApplicationStatus.SUBMITTED
                && application.getStatus() != AccountApplicationStatus.IN_REVIEW) {
            throw new AccountApplicationStateException("This application has already been decided");
        }

        Instant now = Instant.now();
        application.setReviewedBy(operator());
        application.setDecidedAt(now);
        application.setDecisionReason(note);
        if (application.getReviewStartedAt() == null) {
            application.setReviewStartedAt(now);
        }

        if (approved) {
            application.setStatus(AccountApplicationStatus.APPROVED);
            applicationRepository.saveAndFlush(application);
            Account account = openAccount(application);
            application.setAccountId(account.getId());
            application.setAccountNumber(account.getAccountNumber());
            AccountApplication saved = applicationRepository.saveAndFlush(application);

            accountAuditTrail.record(account.getId(), saved.getCustomerId(), "ACCOUNT_APPLICATION_APPROVED",
                    "Approved the " + saved.getAccountType() + " account application and opened account "
                            + account.getAccountNumber(),
                    "account_application_approved", saved.getAccountType().name(), note);
            // The full account number is printed here on purpose: telling the customer his new number is
            // the whole point of this notice. Every other notice masks it, through AccountMask.
            notifyCustomer(saved.getCustomerId(), "Your account is ready", MessageFormat.format(
                    NOTIFICATION_APPROVED, saved.getFullName(), saved.getAccountType(), account.getAccountNumber()),
                    "APPLICATION_APPROVED",
                    java.util.Map.of("accountType", saved.getAccountType().name(),
                            "accountNumber", account.getAccountNumber()));
            return toDto(saved);
        }

        application.setStatus(AccountApplicationStatus.REJECTED);
        AccountApplication saved = applicationRepository.saveAndFlush(application);

        accountAuditTrail.record(null, saved.getCustomerId(), "ACCOUNT_APPLICATION_REJECTED",
                "Rejected the " + saved.getAccountType() + " account application",
                "account_application_rejected", saved.getAccountType().name(), note);
        notifyCustomer(saved.getCustomerId(), "Your account application was declined", MessageFormat.format(
                NOTIFICATION_REJECTED, saved.getFullName(), saved.getAccountType(), note),
                "APPLICATION_REJECTED",
                // The note is the operator's own words, printed as written.
                java.util.Map.of("accountType", saved.getAccountType().name(), "reason", note));

        return toDto(saved);
    }

    @Transactional
    public AccountDto openFromApprovedApplication(Long applicationId) {
        if (!CallerIdentity.isAdmin() && !CallerIdentity.isService()) {
            throw new ForbiddenOperationException("Only the bank opens an account");
        }
        if (applicationId == null) {
            throw new AccountApplicationNotApprovedException(
                    "An account is opened only from an application the bank has approved");
        }
        AccountApplication application = lockOrThrow(applicationId);
        if (application.getStatus() != AccountApplicationStatus.APPROVED) {
            throw new AccountApplicationNotApprovedException(
                    "An account is opened only from an application the bank has approved");
        }
        if (application.getAccountId() != null) {
            throw new AccountAlreadyExistsException("This application has already opened its account");
        }
        Account account = openAccount(application);
        application.setAccountId(account.getId());
        application.setAccountNumber(account.getAccountNumber());
        applicationRepository.saveAndFlush(application);

        accountAuditTrail.record(account.getId(), application.getCustomerId(), "ACCOUNT_OPENED",
                "Opened account " + account.getAccountNumber() + " from application " + application.getId(),
                "account_opened", account.getAccountNumber(), null);

        return accountMapper.toDto(account);
    }

    private Account openAccount(AccountApplication application) {
        String accountNumber = accountNumberAllocator.allocate(application.getAccountType());
        Account account = Account.builder()
                .customerId(application.getCustomerId())
                .accountNumber(accountNumber)
                .iban(accountNumberGenerator.ibanFor(accountNumber))
                .balance(BigDecimal.ZERO)
                .accountType(application.getAccountType())
                .active(true)
                .openingStatus(AccountOpeningStatus.OPEN)
                .applicationId(application.getId())
                .build();
        return accountRepository.saveAndFlush(account);
    }

    private void validateApplicant(AccountApplicationRequest request) {
        LocalDate declaredBirthDate = birthDateOf(request.getNationalId());
        if (!declaredBirthDate.equals(request.getDateOfBirth())) {
            throw new AccountApplicationInvalidException(
                    "The date of birth does not match the national ID");
        }
        if (declaredBirthDate.isAfter(LocalDate.now().minusYears(18))) {
            throw new AccountApplicationInvalidException("An applicant must be at least 18 years old");
        }
    }

    private LocalDate birthDateOf(String nationalId) {
        if (nationalId == null || !nationalId.matches("\\d{14}")) {
            throw new AccountApplicationInvalidException("A national ID is 14 digits");
        }
        char centuryDigit = nationalId.charAt(0);
        int century;
        if (centuryDigit == '2') {
            century = 1900;
        } else if (centuryDigit == '3') {
            century = 2000;
        } else {
            throw new AccountApplicationInvalidException("A national ID starts with 2 or 3");
        }
        try {
            return LocalDate.of(century + Integer.parseInt(nationalId.substring(1, 3)),
                    Integer.parseInt(nationalId.substring(3, 5)),
                    Integer.parseInt(nationalId.substring(5, 7)));
        } catch (DateTimeException e) {
            throw new AccountApplicationInvalidException("The national ID does not carry a real date");
        }
    }

    private AccountApplicationStatus parseStatus(String status) {
        try {
            return AccountApplicationStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new AccountApplicationInvalidException("Unknown application status: " + status);
        }
    }

    private AccountApplication lockOrThrow(Long applicationId) {
        if (applicationId == null) {
            throw new AccountApplicationInvalidException("An application is required");
        }
        return applicationRepository.findByIdForUpdate(applicationId)
                .orElseThrow(() -> new AccountNotFoundException("No account application with id " + applicationId));
    }

    private String operator() {
        String username = CallerIdentity.username();
        return username == null || username.isBlank() ? "system" : username;
    }

    private String text(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private AccountApplicationDto toDto(AccountApplication application) {
        return AccountApplicationDto.builder()
                .id(application.getId())
                .customerId(application.getCustomerId())
                .fullName(application.getFullName())
                .nationalId(application.getNationalId())
                .dateOfBirth(application.getDateOfBirth())
                .address(application.getAddress())
                .city(application.getCity())
                .contactPhone(application.getContactPhone())
                .contactEmail(application.getContactEmail())
                .accountType(application.getAccountType())
                .status(application.getStatus() == null ? null : application.getStatus().name())
                .submittedAt(application.getSubmittedAt())
                .reviewStartedAt(application.getReviewStartedAt())
                .reviewedBy(application.getReviewedBy())
                .decidedAt(application.getDecidedAt())
                .decisionReason(application.getDecisionReason())
                .accountId(application.getAccountId())
                .accountNumber(application.getAccountNumber())
                .build();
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
            CustomerDto customer = response.getData();
            notificationClient.createNotification(CreateNotificationDto.builder()
                    .customerId(customerId)
                    .customerEmail(customer.getEmail())
                    .title(title)
                    .type(type)
                    .message(message)
                    .params(facts)
                    .build());
        } catch (Exception e) {
            log.warn("Notification for customer {} could not be sent", customerId, e);
        }
    }
}
