package com.bankingsystem.loan.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.security.InternalCall;
import com.bankingsystem.loan.client.AccountClient;
import com.bankingsystem.loan.client.CustomerClient;
import com.bankingsystem.loan.client.TransactionClient;
import com.bankingsystem.loan.dto.AccountDto;
import com.bankingsystem.loan.dto.CreateLoanRequest;
import com.bankingsystem.loan.dto.CustomerDto;
import com.bankingsystem.loan.dto.LoanDto;
import com.bankingsystem.loan.dto.LoanMoneyRequest;
import com.bankingsystem.loan.dto.LoanProductDto;
import com.bankingsystem.loan.dto.LoanRepaymentDto;
import com.bankingsystem.loan.dto.LoanTransactionReceipt;
import com.bankingsystem.loan.dto.RepaymentScheduleDto;
import com.bankingsystem.loan.entity.Loan;
import com.bankingsystem.loan.entity.LoanProduct;
import com.bankingsystem.loan.entity.LoanRepayment;
import com.bankingsystem.loan.entity.LoanStatus;
import com.bankingsystem.loan.exception.InsufficientFundsException;
import com.bankingsystem.loan.exception.LoanValidationException;
import com.bankingsystem.loan.exception.PaymentUnavailableException;
import com.bankingsystem.loan.exception.ResourceNotFoundException;
import com.bankingsystem.loan.helper.CallerIdentity;
import com.bankingsystem.loan.helper.LoanCalculator;
import com.bankingsystem.loan.helper.LoanMapper;
import com.bankingsystem.loan.helper.LoanProducts;
import com.bankingsystem.loan.helper.LoanStatusPolicy;
import com.bankingsystem.loan.repository.LoanAuditEventRepository;
import com.bankingsystem.loan.repository.LoanProductRepository;
import com.bankingsystem.loan.repository.LoanRepaymentRepository;
import com.bankingsystem.loan.repository.LoanRepository;

import feign.FeignException;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Service
public class LoanService {

    private final LoanRepository loanRepository;
    private final LoanAuditEventRepository loanAuditEventRepository;

    private final LoanRepaymentRepository loanRepaymentRepository;

    private final LoanProductRepository loanProductRepository;

    private final AccountClient accountClient;
    private final CustomerClient customerClient;
    private final TransactionClient transactionClient;
    private final LoanMapper loanMapper;

    public List<LoanProductDto> getLoanProducts() {
        return loanProductRepository.findByActiveTrueOrderByAnnualInterestRateAsc().stream()
                .map(product -> LoanProductDto.builder()
                        .code(product.getCode())
                        .name(product.getName())
                        .minAmount(product.getMinAmount())
                        .maxAmount(product.getMaxAmount())
                        .minTermMonths(product.getMinTermMonths())
                        .maxTermMonths(product.getMaxTermMonths())
                        .annualInterestRate(product.getAnnualInterestRate())
                        .build())
                .toList();
    }

    @Transactional
    public LoanDto applyLoan(CreateLoanRequest loanRequest) {
        validateLoanRequest(loanRequest);
        CallerIdentity.requireOwnership(loanRequest.getCustomerId());
        requireCustomer(loanRequest.getCustomerId());
        AccountDto account = requireAccount(loanRequest.getAccountId(), loanRequest.getCustomerId());
        if (!account.isActive()) {
            throw new LoanValidationException("Account " + account.getAccountNumber()
                    + " is closed, so the loan cannot be paid into it");
        }

        LoanProduct product = LoanProducts.choose(loanProductRepository.findByActiveTrueOrderByAnnualInterestRateAsc(),
                loanRequest.getAmount(), loanRequest.getTermInMonths(), loanRequest.getProductCode());

        Loan loan = Loan.builder()
                .customerId(loanRequest.getCustomerId())
                .accountId(loanRequest.getAccountId())
                .amount(loanRequest.getAmount())
                .termInMonths(loanRequest.getTermInMonths())
                .interestRate(product.getAnnualInterestRate())
                .productCode(product.getCode())
                .productName(product.getName())
                .status(LoanStatus.PENDING)
                .createdAt(LocalDate.now())
                .dueDate(LocalDate.now().plusMonths(loanRequest.getTermInMonths()))
                .build();

        return dto(loanRepository.save(loan), List.of());
    }

    @Transactional
    public LoanDto approveLoan(Long loanId) {
        CallerIdentity.requireBankWork();
        Loan loan = requireLoan(loanId);
        if (loan.getStatus() != LoanStatus.PENDING) {
            throw new LoanValidationException("Loan " + loanId + " is " + loan.getStatus()
                    + ", so it cannot be approved");
        }
        AccountDto account = asBank(() -> requireAccount(loan.getAccountId(), loan.getCustomerId()));
        if (!account.isActive()) {
            throw new LoanValidationException("Account " + account.getAccountNumber()
                    + " is closed, so the loan cannot be paid into it");
        }

        LoanTransactionReceipt receipt = asBank(() -> disburse(loan));
        loan.setStatus(LoanStatus.ACTIVE);
        loan.setDisbursedAt(LocalDate.now());
        loan.setDisbursedAmount(loan.getAmount());
        loan.setDisbursementReference(receipt.getReferenceNumber());
        Loan saved = loanRepository.save(loan);

        return dto(saved, generateSchedule(saved));
    }

    @Transactional
    public LoanDto rejectLoan(Long loanId) {
        CallerIdentity.requireBankWork();
        Loan loan = requireLoan(loanId);
        if (loan.getStatus() != LoanStatus.PENDING) {
            throw new LoanValidationException("Loan " + loanId + " is " + loan.getStatus()
                    + ", so it cannot be rejected");
        }
        loan.setStatus(LoanStatus.REJECTED);
        return dto(loanRepository.save(loan), List.of());
    }

    @Transactional
    public LoanDto cancelLoan(Long loanId) {
        Loan loan = requireLoan(loanId);
        CallerIdentity.requireOwnership(loan.getCustomerId());
        if (loan.getStatus() != LoanStatus.PENDING) {
            throw new LoanValidationException("Loan " + loanId + " is " + loan.getStatus()
                    + ". Only an application the bank has not decided yet can be cancelled");
        }
        loan.setStatus(LoanStatus.CANCELLED);
        return dto(loanRepository.save(loan), List.of());
    }

    @Transactional
    public LoanDto payInstallment(Long loanId, Long repaymentId, Long accountId) {
        Loan loan = requireLoan(loanId);
        CallerIdentity.requireOwnership(loan.getCustomerId());
        if (loan.getStatus() != LoanStatus.ACTIVE && loan.getStatus() != LoanStatus.OVERDUE) {
            throw new LoanValidationException("Loan " + loanId + " is " + loan.getStatus()
                    + " and takes no repayments");
        }
        LoanRepayment installment = loanRepaymentRepository.findById(repaymentId)
                .filter(row -> loanId.equals(row.getLoanId()))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Installment " + repaymentId + " is not part of loan " + loanId));
        if (Boolean.TRUE.equals(installment.getIsPaid())) {
            throw new LoanValidationException("Installment " + repaymentId + " is already paid");
        }
        AccountDto account = requireAccount(accountId, loan.getCustomerId());
        if (!account.isActive()) {
            throw new LoanValidationException("Account " + account.getAccountNumber()
                    + " is closed, so it cannot pay an installment");
        }
        BigDecimal due = installment.getAmount()
                .subtract(installment.getAmountPaid() == null ? BigDecimal.ZERO : installment.getAmountPaid());
        if (due.compareTo(BigDecimal.ZERO) <= 0) {
            throw new LoanValidationException("Installment " + repaymentId + " has nothing left to pay");
        }

        collect(loan, installment, account, due);

        installment.setIsPaid(true);
        installment.setPaymentDate(LocalDate.now());
        installment.setAmountPaid(due);
        loanRepaymentRepository.save(installment);

        List<LoanRepayment> schedule = loanRepaymentRepository.findByLoanIdOrderByDueDateAsc(loanId);
        loan.setStatus(LoanStatusPolicy.forInstallments(schedule, LocalDate.now()));
        return dto(loanRepository.save(loan), schedule);
    }

    @Transactional
    public LoanDto getLoanById(Long loanId) {
        Loan loan = requireLoan(loanId);
        CallerIdentity.requireOwnership(loan.getCustomerId());
        return dto(loan, refreshStatus(loan), rejectionReason(loan.getId()));
    }

    @Transactional
    public List<LoanDto> getLoansByCustomerId(Long customerId) {
        CallerIdentity.requireOwnership(customerId);
        List<Loan> loans = loanRepository.findByCustomerId(customerId);
        if (loans.isEmpty()) {
            return List.of();
        }
        Map<Long, List<LoanRepayment>> schedules = loanRepaymentRepository
                .findByLoanIdInOrderByDueDateAsc(loans.stream().map(Loan::getId).toList()).stream()
                .collect(Collectors.groupingBy(LoanRepayment::getLoanId));
        Map<Long, String> rejectionReasons = rejectionReasons(loans);
        return loans.stream()
                .map(loan -> dto(loan, refreshStatus(loan, schedules.getOrDefault(loan.getId(), List.of())),
                        rejectionReasons.get(loan.getId())))
                .toList();
    }

    @Transactional
    public List<LoanDto> getAllLoans() {
        CallerIdentity.requireBankWork();
        return withSchedules(loanRepository.findAll());
    }

    @Transactional
    public List<LoanDto> getLoansOfCustomerForStaff(Long customerId) {
        CallerIdentity.requireBankWork();
        return withSchedules(loanRepository.findByCustomerId(customerId));
    }

    public List<LoanDto> getLoansByStatus(String status) {
        CallerIdentity.requireBankWork();
        LoanStatus loanStatus;
        try {
            loanStatus = LoanStatus.valueOf(status.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new LoanValidationException("Invalid loan status: " + status);
        }
        return withSchedules(loanRepository.findByStatus(loanStatus));
    }

    @Transactional
    public List<RepaymentScheduleDto> getRepaymentSchedule(Long loanId) {
        Loan loan = requireLoan(loanId);
        CallerIdentity.requireOwnership(loan.getCustomerId());
        return loanMapper.loanRepaymentsToRepaymentScheduleDtos(refreshStatus(loan));
    }

    @Transactional
    public List<LoanRepaymentDto> getRepaymentsByLoanId(Long loanId) {
        Loan loan = requireLoan(loanId);
        CallerIdentity.requireOwnership(loan.getCustomerId());
        return loanMapper.loanRepaymentsToLoanRepaymentDtos(loanRepaymentRepository.findByLoanIdOrderByDueDateAsc(loanId));
    }

    public LoanCalculator.LoanQuote calculate(BigDecimal amount, Integer termInMonths, String productCode) {
        if (amount == null || termInMonths == null) {
            throw new LoanValidationException("Amount and term are required");
        }
        LoanProduct product = LoanProducts.choose(
                loanProductRepository.findByActiveTrueOrderByAnnualInterestRateAsc(), amount, termInMonths,
                productCode);
        return LoanCalculator.quote(amount, termInMonths, product.getAnnualInterestRate());
    }

    @Transactional
    public int markOverdueLoans() {
        List<LoanStatus> open = List.of(LoanStatus.ACTIVE, LoanStatus.OVERDUE);
        List<Loan> loans = loanRepository.findByStatusIn(open);
        if (loans.isEmpty()) {
            return 0;
        }
        Map<Long, List<LoanRepayment>> schedules = loanRepaymentRepository
                .findByLoanIdInOrderByDueDateAsc(loans.stream().map(Loan::getId).toList()).stream()
                .collect(Collectors.groupingBy(LoanRepayment::getLoanId));
        int changed = 0;
        for (Loan loan : loans) {
            List<LoanRepayment> schedule = schedules.getOrDefault(loan.getId(), List.of());
            LoanStatus derived = LoanStatusPolicy.forInstallments(schedule, LocalDate.now());
            if (derived != loan.getStatus()) {
                loan.setStatus(derived);
                loanRepository.save(loan);
                changed++;
            }
        }
        return changed;
    }

    private List<LoanDto> withSchedules(List<Loan> loans) {
        if (loans.isEmpty()) {
            return List.of();
        }
        Map<Long, List<LoanRepayment>> schedules = loanRepaymentRepository
                .findByLoanIdInOrderByDueDateAsc(loans.stream().map(Loan::getId).toList()).stream()
                .collect(Collectors.groupingBy(LoanRepayment::getLoanId));
        Map<Long, String> rejectionReasons = rejectionReasons(loans);
        return loans.stream()
                .map(loan -> dto(loan, refreshStatus(loan, schedules.getOrDefault(loan.getId(), List.of())),
                        rejectionReasons.get(loan.getId())))
                .toList();
    }

    private List<LoanRepayment> refreshStatus(Loan loan) {
        return refreshStatus(loan, loanRepaymentRepository.findByLoanIdOrderByDueDateAsc(loan.getId()));
    }

    private List<LoanRepayment> refreshStatus(Loan loan, List<LoanRepayment> schedule) {
        if (loan.getStatus() != LoanStatus.ACTIVE && loan.getStatus() != LoanStatus.OVERDUE) {
            return schedule;
        }
        LoanStatus derived = LoanStatusPolicy.forInstallments(schedule, LocalDate.now());
        if (derived != loan.getStatus()) {
            loan.setStatus(derived);
            loanRepository.save(loan);
        }
        return schedule;
    }

    private LoanTransactionReceipt disburse(Loan loan) {
        LoanMoneyRequest request = LoanMoneyRequest.builder()
                .accountId(loan.getAccountId())
                .loanId(loan.getId())
                .amount(loan.getAmount())
                .description("Loan " + loan.getId() + " paid out")
                .build();
        try {
            ApiResponse<LoanTransactionReceipt> response = transactionClient
                    .disburse("loan-disbursement-" + loan.getId(), request);
            if (response == null || !response.isSuccess() || response.getData() == null) {
                throw new PaymentUnavailableException("The payout did not go through, so the loan stays under review");
            }
            return response.getData();
        } catch (FeignException e) {
            throw new PaymentUnavailableException("The payout did not go through, so the loan stays under review");
        }
    }

    private void collect(Loan loan, LoanRepayment installment, AccountDto account, BigDecimal due) {
        LoanMoneyRequest request = LoanMoneyRequest.builder()
                .accountId(account.getId())
                .loanId(loan.getId())
                .installment(installmentNumber(loan, installment))
                .amount(due)
                .description("Loan " + loan.getId() + " installment " + installmentNumber(loan, installment))
                .build();
        try {
            ApiResponse<LoanTransactionReceipt> response = transactionClient
                    .collect("loan-repayment-" + installment.getId(), request);
            if (response == null || !response.isSuccess() || response.getData() == null
                    || !"COMPLETED".equals(response.getData().getTransactionStatus())) {
                throw new PaymentUnavailableException("The repayment did not go through, so nothing was taken");
            }
        } catch (FeignException.UnprocessableEntity e) {
            throw new InsufficientFundsException("Account " + account.getAccountNumber()
                    + " does not hold " + due.toPlainString() + " for this installment");
        } catch (FeignException e) {
            throw new PaymentUnavailableException("The repayment did not go through, so nothing was taken");
        }
    }

    private Integer installmentNumber(Loan loan, LoanRepayment installment) {
        List<LoanRepayment> schedule = loanRepaymentRepository.findByLoanIdOrderByDueDateAsc(loan.getId());
        for (int i = 0; i < schedule.size(); i++) {
            if (Objects.equals(schedule.get(i).getId(), installment.getId())) {
                return i + 1;
            }
        }
        return null;
    }

    private List<LoanRepayment> generateSchedule(Loan loan) {
        List<LoanRepayment> existing = loanRepaymentRepository.findByLoanIdOrderByDueDateAsc(loan.getId());
        if (!existing.isEmpty()) {
            return existing;
        }
        LoanCalculator.LoanQuote quote = LoanCalculator.quote(loan.getAmount(), loan.getTermInMonths(),
                loan.getInterestRate());
        LocalDate start = loan.getDisbursedAt() == null ? LocalDate.now() : loan.getDisbursedAt();
        List<LoanRepayment> schedule = quote.schedule().stream()
                .map(entry -> LoanRepayment.builder()
                        .loanId(loan.getId())
                        .dueDate(start.plusMonths(entry.month()))
                        .amount(entry.payment())
                        .isPaid(false)
                        .amountPaid(BigDecimal.ZERO)
                        .lateFee(BigDecimal.ZERO)
                        .createdAt(LocalDate.now())
                        .build())
                .toList();
        return loanRepaymentRepository.saveAll(schedule);
    }

    private LoanDto dto(Loan loan, List<LoanRepayment> schedule) {
        return dto(loan, schedule, null);
    }

    private LoanDto dto(Loan loan, List<LoanRepayment> schedule, String rejectionReason) {
        LoanCalculator.LoanQuote quote = quoteOrEmpty(loan);
        BigDecimal repaid = schedule.stream()
                .map(LoanRepayment::getAmountPaid)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal outstanding = schedule.isEmpty()
                ? quote.totalPayment()
                : schedule.stream()
                        .map(row -> Boolean.TRUE.equals(row.getIsPaid())
                                ? BigDecimal.ZERO
                                : row.getAmount().subtract(row.getAmountPaid() == null
                                        ? BigDecimal.ZERO
                                        : row.getAmountPaid()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        LocalDate nextDueDate = schedule.stream()
                .filter(row -> !Boolean.TRUE.equals(row.getIsPaid()))
                .map(LoanRepayment::getDueDate)
                .filter(Objects::nonNull)
                .min(Comparator.naturalOrder())
                .orElse(null);

        return LoanDto.builder()
                .id(loan.getId())
                .customerId(loan.getCustomerId())
                .accountId(loan.getAccountId())
                .amount(loan.getAmount())
                .termInMonths(loan.getTermInMonths())
                .interestRate(loan.getInterestRate())
                .productCode(loan.getProductCode())
                .productName(loan.getProductName())
                .status(loan.getStatus() == null ? null : loan.getStatus().name())
                .rejectionReason(rejectionReason)
                .createdAt(loan.getCreatedAt())
                .dueDate(loan.getDueDate())
                .disbursedAt(loan.getDisbursedAt())
                .disbursementReference(loan.getDisbursementReference())
                .monthlyPayment(quote.monthlyPayment())
                .totalPayable(quote.totalPayment())
                .totalInterest(quote.totalInterest())
                .amountRepaid(repaid)
                .outstandingBalance(outstanding)
                .installmentsPaid((int) schedule.stream()
                        .filter(row -> Boolean.TRUE.equals(row.getIsPaid()))
                        .count())
                .installmentsTotal(schedule.isEmpty() ? loan.getTermInMonths() : schedule.size())
                .nextDueDate(nextDueDate)
                .build();
    }

    private String rejectionReason(Long loanId) {
        return loanAuditEventRepository.findByLoanIdInAndActionOrderByOccurredAtDescIdDesc(
                        List.of(loanId), "LOAN_REJECTED").stream()
                .map(event -> event.getReason())
                .filter(reason -> reason != null && !reason.isBlank())
                .findFirst()
                .orElse(null);
    }

    private Map<Long, String> rejectionReasons(List<Loan> loans) {
        if (loans.isEmpty()) {
            return Map.of();
        }
        return loanAuditEventRepository.findByLoanIdInAndActionOrderByOccurredAtDescIdDesc(
                        loans.stream().map(Loan::getId).toList(), "LOAN_REJECTED").stream()
                .filter(event -> event.getReason() != null && !event.getReason().isBlank())
                .collect(Collectors.toMap(
                        event -> event.getLoanId(),
                        event -> event.getReason(),
                        (first, later) -> first));
    }

    private LoanCalculator.LoanQuote quoteOrEmpty(Loan loan) {
        if (loan.getAmount() == null || loan.getTermInMonths() == null || loan.getInterestRate() == null
                || loan.getTermInMonths() <= 0) {
            return new LoanCalculator.LoanQuote(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, List.of());
        }
        return LoanCalculator.quote(loan.getAmount(), loan.getTermInMonths(), loan.getInterestRate());
    }

    private void validateLoanRequest(CreateLoanRequest loanRequest) {
        if (loanRequest == null) {
            throw new LoanValidationException("A loan application is required");
        }
        if (loanRequest.getCustomerId() == null) {
            throw new LoanValidationException("A customer is required");
        }
        if (loanRequest.getAccountId() == null) {
            throw new LoanValidationException("The account the loan is paid into is required");
        }
        if (loanRequest.getAmount() == null || loanRequest.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new LoanValidationException("Loan amount must be greater than zero");
        }
        if (loanRequest.getTermInMonths() == null || loanRequest.getTermInMonths() <= 0) {
            throw new LoanValidationException("Loan term must be greater than zero months");
        }
    }

    /**
     * The payout and the account it lands in are the bank's own work, so the calls behind them
     * carry the bank's identity and no person's token, even when an operator started them.
     */
    private <T> T asBank(Supplier<T> work) {
        AuthenticatedCaller person = CallerContext.current();
        CallerContext.set(new AuthenticatedCaller("service", null, null, InternalCall.ROLE));
        try {
            return work.get();
        } finally {
            if (person == null) {
                CallerContext.clear();
            } else {
                CallerContext.set(person);
            }
        }
    }

    private Loan requireLoan(Long loanId) {
        return loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found with id: " + loanId));
    }

    private CustomerDto requireCustomer(Long customerId) {
        ApiResponse<CustomerDto> response = customerClient.getCustomerById(customerId);
        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new LoanValidationException("Customer not found with id: " + customerId);
        }
        return response.getData();
    }

    private AccountDto requireAccount(Long accountId, Long customerId) {
        ApiResponse<AccountDto> response = accountClient.getAccountById(accountId);
        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new LoanValidationException("Bank account not found with id: " + accountId);
        }
        AccountDto account = response.getData();
        if (!account.getCustomerId().equals(customerId)) {
            throw new LoanValidationException("Bank account " + accountId
                    + " does not belong to customer " + customerId);
        }
        return account;
    }
}
