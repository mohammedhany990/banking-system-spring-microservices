package com.bankingsystem.card.client.fallback;

import org.springframework.stereotype.Component;

import com.bankingsystem.card.client.TransactionClient;
import com.bankingsystem.card.dto.TransactionResponse;
import com.bankingsystem.card.dto.transactions.WithdrawRequest;
import com.bankingsystem.contract.ApiResponse;

import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class TransactionClientFallback implements TransactionClient {

    @Override
    public ApiResponse<TransactionResponse> withdraw(WithdrawRequest withdrawRequest, String idempotencyKey) {
        log.error("Fallback: the account could not be debited for a card payment of {}", withdrawRequest.getAmount());
        return ApiResponse.<TransactionResponse>builder()
                .success(false)
                .message("The account behind the card could not be debited")
                .data(null)
                .build();
    }
}
