package com.bankingsystem.transaction.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.entity.Beneficiary;
import com.bankingsystem.transaction.entity.BillPayment;
import com.bankingsystem.transaction.entity.StandingOrder;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.BeneficiaryRepository;
import com.bankingsystem.transaction.repository.BillPaymentRepository;
import com.bankingsystem.transaction.repository.StandingOrderRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentExtrasService {

    private static final Map<String, String> BILLERS = Map.of(
            "ELEC", "Electricity Company",
            "WATER", "Water Utility",
            "INTERNET", "Home Internet",
            "MOBILE", "Mobile Top-Up");

    private final BeneficiaryRepository beneficiaryRepository;
    private final StandingOrderRepository standingOrderRepository;
    private final BillPaymentRepository billPaymentRepository;
    private final TransactionService transactionService;
    private final com.bankingsystem.transaction.client.AccountClient accountClient;

    @Transactional
    public Beneficiary addBeneficiary(String accountNumber, String nickname) {
        Long customerId = requireCustomer();
        if (accountNumber == null || accountNumber.isBlank() || nickname == null || nickname.isBlank()) {
            throw new InvalidTransactionException("Account number and nickname are required");
        }
        com.bankingsystem.contract.ApiResponse<com.bankingsystem.transaction.dto.AccountDto> resolved;
        try {
            resolved = accountClient.resolve(accountNumber.trim());
        } catch (feign.FeignException.NotFound e) {
            throw new InvalidTransactionException("No account matches that number");
        }
        if (resolved == null || !resolved.isSuccess() || resolved.getData() == null) {
            throw new InvalidTransactionException("Could not verify that account number right now");
        }
        if (!resolved.getData().isActive()) {
            throw new InvalidTransactionException("That account is not active");
        }
        return beneficiaryRepository.save(Beneficiary.builder()
                .customerId(customerId)
                .accountId(resolved.getData().getId())
                .accountNumber(accountNumber.trim())
                .nickname(nickname.trim())
                .createdAt(LocalDateTime.now())
                .build());
    }

    public List<Beneficiary> listBeneficiaries() {
        return beneficiaryRepository.findByCustomerId(requireCustomer());
    }

    @Transactional
    public void deleteBeneficiary(Long id) {
        Beneficiary beneficiary = beneficiaryRepository.findById(id)
                .orElseThrow(() -> new InvalidTransactionException("Beneficiary not found"));
        CallerIdentity.requireOwnership(beneficiary.getCustomerId());
        beneficiaryRepository.delete(beneficiary);
    }

    @Transactional
    public StandingOrder createStandingOrder(Long fromAccountId, Long toAccountId, BigDecimal amount,
            String description, StandingOrder.Frequency frequency, LocalDate firstExecutionDate) {
        Long customerId = requireCustomer();
        if (fromAccountId == null || toAccountId == null || amount == null
                || amount.compareTo(BigDecimal.ZERO) <= 0 || frequency == null || firstExecutionDate == null) {
            throw new InvalidTransactionException("fromAccountId, toAccountId, positive amount, frequency and first execution date are required");
        }
        if (fromAccountId.equals(toAccountId)) {
            throw new InvalidTransactionException("Standing order must move money between two different accounts");
        }
        if (firstExecutionDate.isBefore(LocalDate.now())) {
            throw new InvalidTransactionException("First execution date cannot be in the past");
        }
        AccountDto from = transactionService.getAccountForInternal(fromAccountId);
        CallerIdentity.requireOwnership(from.getCustomerId());
        return standingOrderRepository.save(StandingOrder.builder()
                .customerId(customerId)
                .fromAccountId(fromAccountId)
                .toAccountId(toAccountId)
                .amount(amount)
                .description(description)
                .frequency(frequency)
                .nextExecutionDate(firstExecutionDate)
                .active(true)
                .failureCount(0)
                .build());
    }

    public List<StandingOrder> listStandingOrders() {
        return standingOrderRepository.findByCustomerId(requireCustomer());
    }

    @Transactional
    public void cancelStandingOrder(Long id) {
        StandingOrder order = standingOrderRepository.findById(id)
                .orElseThrow(() -> new InvalidTransactionException("Standing order not found"));
        CallerIdentity.requireOwnership(order.getCustomerId());
        order.setActive(false);
        standingOrderRepository.save(order);
    }

    @Transactional
    public int executeDueStandingOrders() {
        List<StandingOrder> due = standingOrderRepository
                .findByActiveTrueAndNextExecutionDateLessThanEqual(LocalDate.now());
        int executed = 0;
        for (StandingOrder order : due) {
            try {
                transactionService.executeStandingOrder(order);
                order.setLastExecutedDate(LocalDate.now());
                order.setNextExecutionDate(advance(order.getNextExecutionDate(), order.getFrequency()));
                order.setFailureCount(0);
                executed++;
            } catch (Exception e) {
                log.warn("Standing order {} failed: {}", order.getId(), e.getMessage());
                order.setFailureCount(order.getFailureCount() + 1);
                order.setNextExecutionDate(advance(order.getNextExecutionDate(), order.getFrequency()));
            }
            standingOrderRepository.save(order);
        }
        return executed;
    }

    private LocalDate advance(LocalDate date, StandingOrder.Frequency frequency) {
        LocalDate next = frequency == StandingOrder.Frequency.WEEKLY ? date.plusWeeks(1) : date.plusMonths(1);
        while (next.isBefore(LocalDate.now())) {
            next = frequency == StandingOrder.Frequency.WEEKLY ? next.plusWeeks(1) : next.plusMonths(1);
        }
        return next;
    }

    public List<Map<String, String>> listBillers() {
        return BILLERS.entrySet().stream()
                .map(e -> Map.of("code", e.getKey(), "name", e.getValue()))
                .toList();
    }

    @Transactional
    public BillPayment payBill(Long accountId, String billerCode, String billReference, BigDecimal amount,
            String idempotencyKey) {
        Long customerId = requireCustomer();
        String billerName = BILLERS.get(billerCode == null ? "" : billerCode.toUpperCase());
        if (billerName == null) {
            throw new InvalidTransactionException("Unknown biller code: " + billerCode);
        }
        if (billReference == null || billReference.isBlank()) {
            throw new InvalidTransactionException("Bill reference is required");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidTransactionException("Amount must be positive");
        }
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            var existing = billPaymentRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        AccountDto account = transactionService.getAccountForInternal(accountId);
        CallerIdentity.requireOwnership(account.getCustomerId());

        transactionService.executeBillDebit(accountId, amount,
                "Bill payment: " + billerName + " (" + billReference + ")", idempotencyKey);

        return billPaymentRepository.save(BillPayment.builder()
                .customerId(customerId)
                .accountId(accountId)
                .billerCode(billerCode.toUpperCase())
                .billerName(billerName)
                .billReference(billReference.trim())
                .amount(amount)
                .status("SUCCESS")
                .paidAt(LocalDateTime.now())
                .idempotencyKey(idempotencyKey)
                .build());
    }

    public List<BillPayment> listBillPayments() {
        return billPaymentRepository.findByCustomerIdOrderByPaidAtDesc(requireCustomer());
    }

    private Long requireCustomer() {
        Long customerId = CallerIdentity.customerId();
        if (customerId == null && !CallerIdentity.isAdmin()) {
            throw new InvalidTransactionException("Caller identity is required");
        }
        return customerId;
    }
}
