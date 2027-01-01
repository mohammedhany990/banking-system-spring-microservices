package com.bankingsystem.card.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import com.bankingsystem.card.dto.TransactionResponse;
import com.bankingsystem.card.dto.transactions.WithdrawRequest;
import com.bankingsystem.contract.ApiResponse;

@FeignClient(name = "transaction-service")
public interface TransactionClient {

    @PostMapping("/api/v1/internal/transactions/withdraw")
    ApiResponse<TransactionResponse> withdraw(@RequestBody WithdrawRequest withdrawRequest,
            @RequestHeader("Idempotency-Key") String idempotencyKey);
}
