package com.bankingsystem.admin.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.bankingsystem.admin.dto.CardView;
import com.bankingsystem.contract.ApiResponse;

@FeignClient(name = "card-service", path = "/api/v1/admin/cards")
public interface CardClient {

    @GetMapping("/account/{accountId}")
    ApiResponse<List<CardView>> cardsOfAccount(@PathVariable("accountId") Long accountId);
}
