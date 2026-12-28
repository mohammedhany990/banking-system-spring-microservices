package com.bankingsystem.transaction.controller;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.transaction.dto.AccountStatementResponse;
import com.bankingsystem.transaction.dto.DepositRequest;
import com.bankingsystem.transaction.dto.LoanMoneyRequest;
import com.bankingsystem.transaction.dto.TransactionDateRangeRequest;
import com.bankingsystem.transaction.dto.TransactionResponse;
import com.bankingsystem.transaction.dto.TransferRequest;
import com.bankingsystem.transaction.dto.TransferToAccountRequest;
import com.bankingsystem.transaction.entity.TransactionType;
import com.bankingsystem.transaction.dto.WithdrawRequest;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.PageResponse;
import com.bankingsystem.transaction.dto.TransferConfirmationRequest;
import com.bankingsystem.transaction.dto.TransferConfirmationResponse;
import com.bankingsystem.transaction.dto.TransferHistoryRow;
import com.bankingsystem.transaction.dto.UpcomingPayment;
import com.bankingsystem.transaction.service.TransferConfirmationService;
import com.bankingsystem.transaction.service.TransferHistoryService;
import com.bankingsystem.transaction.service.UpcomingPaymentService;
import com.bankingsystem.transaction.service.TransactionService;
import com.bankingsystem.transaction.statement.StatementLanguage;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private final TransactionService transactionService;
    private final TransferHistoryService transferHistoryService;
    private final TransferConfirmationService transferConfirmationService;
    private final UpcomingPaymentService upcomingPaymentService;

    @PostMapping("/deposit")
    public ResponseEntity<ApiResponse<TransactionResponse>> deposit(
            @Valid @RequestBody DepositRequest depositRequest,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.ok(ApiResponse.<TransactionResponse>builder()
                .success(true)
                .message("Deposit successful")
                .data(transactionService.deposit(depositRequest, idempotencyKey))
                .build());
    }

    @PostMapping("/withdraw")
    public ResponseEntity<ApiResponse<TransactionResponse>> withdraw(
            @Valid @RequestBody WithdrawRequest withdrawRequest,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.ok(ApiResponse.<TransactionResponse>builder()
                .success(true)
                .message("Withdrawal successful")
                .data(transactionService.withdraw(withdrawRequest, idempotencyKey))
                .build());
    }

    @PostMapping("/loan-disbursement")
    public ResponseEntity<ApiResponse<TransactionResponse>> disburseLoan(
            @Valid @RequestBody LoanMoneyRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.ok(ApiResponse.<TransactionResponse>builder()
                .success(true)
                .message("Loan paid out")
                .data(transactionService.disburseLoan(request, idempotencyKey))
                .build());
    }

    @PostMapping("/loan-repayment")
    public ResponseEntity<ApiResponse<TransactionResponse>> collectLoanRepayment(
            @Valid @RequestBody LoanMoneyRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.ok(ApiResponse.<TransactionResponse>builder()
                .success(true)
                .message("Loan repayment received")
                .data(transactionService.collectLoanRepayment(request, idempotencyKey))
                .build());
    }

    @PostMapping("/transfer-confirmations")
    public ResponseEntity<ApiResponse<TransferConfirmationResponse>> requestTransferConfirmation(
            @Valid @RequestBody TransferConfirmationRequest request) {
        return ResponseEntity.ok(ApiResponse.<TransferConfirmationResponse>builder()
                .success(true)
                .message("A code was emailed to you")
                .data(transferConfirmationService.request(request.getFromAccountId(), request.getToAccountNumber(),
                        request.getAmount(), request.getDescription()))
                .build());
    }

    @PostMapping("/transfer")
    public ResponseEntity<ApiResponse<TransactionResponse>> transfer(
            @Valid @RequestBody TransferRequest transferRequest,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-Confirmation-Id", required = false) String confirmationId,
            @RequestHeader(value = "X-Transfer-Code", required = false) String transferCode) {
        return ResponseEntity.ok(ApiResponse.<TransactionResponse>builder()
                .success(true)
                .message("Transfer successful")
                .data(transactionService.transfer(transferRequest, idempotencyKey, confirmationId, transferCode))
                .build());
    }

    @PostMapping("/transfer-to-account")
    public ResponseEntity<ApiResponse<TransactionResponse>> transferToAccount(
            @Valid @RequestBody TransferToAccountRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-Confirmation-Id", required = false) String confirmationId,
            @RequestHeader(value = "X-Transfer-Code", required = false) String transferCode) {
        return ResponseEntity.ok(ApiResponse.<TransactionResponse>builder()
                .success(true)
                .message("Transfer successful")
                .data(transactionService.transferToAccount(request, idempotencyKey, confirmationId, transferCode))
                .build());
    }

    @GetMapping("/upcoming-payments")
    public ResponseEntity<ApiResponse<List<UpcomingPayment>>> upcomingPayments() {
        return ResponseEntity.ok(ApiResponse.<List<UpcomingPayment>>builder()
                .success(true)
                .message("Upcoming payments fetched")
                .data(upcomingPaymentService.next())
                .build());
    }

    @GetMapping("/transfers")
    public ResponseEntity<ApiResponse<PageResponse<TransferHistoryRow>>> transferHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.<PageResponse<TransferHistoryRow>>builder()
                .success(true)
                .message("Transfers fetched successfully")
                .data(transferHistoryService.page(page, size))
                .build());
    }

    @GetMapping("/account/{accountId}")
    public ResponseEntity<ApiResponse<PageResponse<TransactionResponse>>> getAccountHistory(
            @PathVariable Long accountId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.<PageResponse<TransactionResponse>>builder()
                .success(true)
                .message("Transactions fetched successfully")
                .data(transactionService.searchAccountHistory(
                        accountId, from, to, type, minAmount, maxAmount, search, page, size))
                .build());
    }

    @GetMapping("/account/{accountId}/statement-detail")
    public ResponseEntity<ApiResponse<AccountStatementResponse>> getAccountStatementDetail(
            @PathVariable Long accountId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(defaultValue = "500") int limit) {
        return ResponseEntity.ok(ApiResponse.<AccountStatementResponse>builder()
                .success(true)
                .message("Statement fetched successfully")
                .data(transactionService.getAccountStatement(accountId, from, to, limit))
                .build());
    }

    @GetMapping("/account/{accountId}/statement")
    public ResponseEntity<String> getAccountStatement(
            @PathVariable Long accountId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        String csv = transactionService.getAccountStatementCsv(accountId, from, to);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=statement-" + accountId + ".csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    /**
     * The statement as a PDF the bank produced, beside the CSV and the printable page. Same period
     * parameters as those two, plus the language the customer is reading the account in.
     */
    @GetMapping("/account/{accountId}/statement.pdf")
    public ResponseEntity<byte[]> getAccountStatementPdf(
            @PathVariable Long accountId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(required = false) String lang,
            @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage) {
        byte[] pdf = transactionService.getAccountStatementPdf(accountId, from, to,
                StatementLanguage.resolve(lang, acceptLanguage));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=statement-" + accountId + ".pdf")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @PostMapping("/transactions-between")
    public ResponseEntity<ApiResponse<List<TransactionResponse>>> getTransactionsBetweenDates(
            @RequestBody TransactionDateRangeRequest dateRangeRequest) {
        return ResponseEntity.ok(ApiResponse.<List<TransactionResponse>>builder()
                .success(true)
                .message("Transactions fetched successfully")
                .data(transactionService.getTransactionsBetweenDates(dateRangeRequest))
                .build());
    }
}
