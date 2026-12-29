package com.bankingsystem.transaction.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.BillerView;
import com.bankingsystem.transaction.dto.BillersResponse;
import com.bankingsystem.transaction.entity.BillPayment;
import com.bankingsystem.transaction.exception.BillAmountAboveLimitException;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.BillPaymentRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Paying a bill: the payment is written down first, the money is asked for second, and the
 * record is finished last. A failure between those steps leaves a row that says what was
 * attempted instead of a balance that changed with nothing to explain it.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BillPaymentService {

    /**
     * The biller catalogue. The codes are what the API and the screens exchange; the names are the
     * bank's own wording, in each language, and are what the screen prints and what the sentence on
     * the ledger is written from. This is the only copy of them.
     */
    private static final List<BillerView> BILLERS = List.of(
            new BillerView("ELEC", "Electricity Company", "شركة الكهرباء"),
            new BillerView("WATER", "Water Utility", "شركة المياه"),
            new BillerView("INTERNET", "Home Internet", "الإنترنت المنزلي"),
            new BillerView("MOBILE", "Mobile Top-Up", "شحن رصيد الموبايل"));

    private final BillPaymentRepository billPaymentRepository;
    private final BillPaymentLedger billPaymentLedger;
    private final TransactionService transactionService;

    /** The most one bill may cost. Above it the payment is refused before any money moves. */
    @Value("${BILL_PAYMENT_MAX_AMOUNT:50000}")
    private BigDecimal maxAmount;

    public BillersResponse billers() {
        return new BillersResponse(BILLERS.stream()
                .sorted(java.util.Comparator.comparing(BillerView::code))
                .toList(), maxAmount);
    }

    public BillPayment pay(Long accountId, String billerCode, String billReference, BigDecimal amount,
            String idempotencyKey) {
        String code = billerCode == null ? "" : billerCode.trim().toUpperCase();
        String billerName = BILLERS.stream()
                .filter(biller -> biller.code().equals(code))
                .map(BillerView::name)
                .findFirst()
                .orElse(null);
        if (billerName == null) {
            throw new InvalidTransactionException("Unknown biller code: " + billerCode);
        }
        if (billReference == null || billReference.isBlank()) {
            throw new InvalidTransactionException("Bill reference is required");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidTransactionException("Amount must be positive");
        }
        if (maxAmount != null && amount.compareTo(maxAmount) > 0) {
            throw new BillAmountAboveLimitException(maxAmount);
        }

        AccountDto account = transactionService.getAccountForInternal(accountId);
        CallerIdentity.requireOwnership(account.getCustomerId());
        Long customerId = account.getCustomerId();
        String key = idempotencyKey == null || idempotencyKey.isBlank()
                ? "bill-" + UUID.randomUUID()
                : idempotencyKey.trim();

        BillPayment payment = billPaymentRepository.findByCustomerIdAndIdempotencyKey(customerId, key).orElse(null);
        if (payment != null && BillPaymentLedger.COMPLETED.equals(payment.getStatus())) {
            return payment;
        }
        if (payment == null) {
            payment = startPayment(customerId, account.getId(), code, billerName, billReference.trim(), amount, key);
        }
        if (BillPaymentLedger.COMPLETED.equals(payment.getStatus())) {
            return payment;
        }

        try {
            transactionService.executeBillDebit(customerId, payment.getAccountId(), payment.getAmount(),
                    "Bill payment: " + payment.getBillerName() + " (" + payment.getBillReference() + ")",
                    "bill_payment", payment.getBillerName(), payment.getBillReference(), key);
        } catch (RuntimeException failure) {
            if (transactionService.billDebitApplied(customerId, key)) {
                log.warn("Bill payment {} reported {} but the ledger holds its debit", key, failure.getMessage());
                return billPaymentLedger.recordCompleted(payment);
            }
            billPaymentLedger.recordFailed(payment);
            throw failure;
        }
        return billPaymentLedger.recordCompleted(payment);
    }

    public List<BillPayment> list() {
        return billPaymentRepository.findByCustomerIdAndStatusOrderByPaidAtDesc(CallerIdentity.requireCustomerId(),
                BillPaymentLedger.COMPLETED);
    }

    /**
     * The row that makes a retry safe. Two requests carrying the same key race here: the unique
     * key on the customer and the key lets one of them write the row, and the other is answered
     * with what the first one recorded instead of charging the same bill twice.
     */
    private BillPayment startPayment(Long customerId, Long accountId, String billerCode, String billerName,
            String billReference, BigDecimal amount, String key) {
        try {
            return billPaymentLedger.recordPending(BillPayment.builder()
                    .customerId(customerId)
                    .accountId(accountId)
                    .billerCode(billerCode)
                    .billerName(billerName)
                    .billReference(billReference)
                    .amount(amount)
                    .idempotencyKey(key)
                    .build());
        } catch (DataIntegrityViolationException concurrent) {
            BillPayment recorded = billPaymentRepository.findByCustomerIdAndIdempotencyKey(customerId, key)
                    .orElseThrow(() -> concurrent);
            if (BillPaymentLedger.COMPLETED.equals(recorded.getStatus())) {
                return recorded;
            }
            throw new InvalidTransactionException("This payment is already being processed");
        }
    }
}
