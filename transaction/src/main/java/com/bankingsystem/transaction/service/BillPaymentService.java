package com.bankingsystem.transaction.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.entity.BillPayment;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.BillPaymentRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BillPaymentService {

    private static final Map<String, String> BILLERS = Map.of(
            "ELEC", "Electricity Company",
            "WATER", "Water Utility",
            "INTERNET", "Home Internet",
            "MOBILE", "Mobile Top-Up");

    private final BillPaymentRepository billPaymentRepository;
    private final TransactionService transactionService;

    public List<Map<String, String>> billers() {
        return BILLERS.entrySet().stream()
                .map(entry -> Map.of("code", entry.getKey(), "name", entry.getValue()))
                .toList();
    }

    @Transactional
    public BillPayment pay(Long accountId, String billerCode, String billReference, BigDecimal amount,
            String idempotencyKey) {
        Long customerId = CallerIdentity.requireCustomerId();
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
                .status("COMPLETED")
                .paidAt(LocalDateTime.now())
                .idempotencyKey(idempotencyKey)
                .build());
    }

    public List<BillPayment> list() {
        return billPaymentRepository.findByCustomerIdOrderByPaidAtDesc(CallerIdentity.requireCustomerId());
    }
}
