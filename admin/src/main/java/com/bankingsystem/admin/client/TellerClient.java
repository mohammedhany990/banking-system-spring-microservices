package com.bankingsystem.admin.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import com.bankingsystem.admin.dto.TellerDepositRequest;
import com.bankingsystem.admin.dto.TellerDepositView;
import com.bankingsystem.admin.dto.TellerPage;
import com.bankingsystem.admin.dto.TellerReversalRequest;
import com.bankingsystem.admin.dto.TellerWithdrawalRequest;
import com.bankingsystem.admin.dto.TellerWithdrawalPage;
import com.bankingsystem.admin.dto.TellerWithdrawalView;
import com.bankingsystem.admin.dto.TreasurySnapshot;
import com.bankingsystem.contract.ApiResponse;

@FeignClient(name = "transaction-service", contextId = "tellerClient", path = "/api/v1/admin/teller")
public interface TellerClient {

    @PostMapping("/deposits")
    ApiResponse<TellerDepositView> deposit(@RequestBody TellerDepositRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey);

    @GetMapping("/withdrawals")
    ApiResponse<TellerWithdrawalPage> withdrawals(@RequestParam(value = "accountId", required = false) Long accountId,
            @RequestParam("page") int page, @RequestParam("size") int size);

    @PostMapping("/withdrawals")
    ApiResponse<TellerWithdrawalView> withdraw(@RequestBody TellerWithdrawalRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey);

    @PostMapping("/deposits/{transactionId}/reversal")
    ApiResponse<TellerDepositView> reverse(@PathVariable("transactionId") Long transactionId,
            @RequestBody TellerReversalRequest request);

    @GetMapping("/deposits")
    ApiResponse<TellerPage> deposits(@RequestParam(value = "accountId", required = false) Long accountId,
            @RequestParam("page") int page, @RequestParam("size") int size);

    @GetMapping("/treasury")
    ApiResponse<TreasurySnapshot> treasury();
}
