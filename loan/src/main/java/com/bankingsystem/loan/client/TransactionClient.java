package com.bankingsystem.loan.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.loan.dto.LoanMoneyRequest;
import com.bankingsystem.loan.dto.LoanTransactionReceipt;

@FeignClient(name = "transaction-service")
public interface TransactionClient {

    @PostMapping("/api/v1/transactions/loan-disbursement")
    ApiResponse<LoanTransactionReceipt> disburse(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody LoanMoneyRequest request);

    @PostMapping("/api/v1/transactions/loan-repayment")
    ApiResponse<LoanTransactionReceipt> collect(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody LoanMoneyRequest request);
}
