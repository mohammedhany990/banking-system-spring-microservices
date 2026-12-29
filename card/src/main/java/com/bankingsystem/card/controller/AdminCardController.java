package com.bankingsystem.card.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.card.dto.CardDto;
import com.bankingsystem.card.helper.CallerIdentity;
import com.bankingsystem.card.service.CardService;
import com.bankingsystem.contract.ApiResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/cards")
@RequiredArgsConstructor
public class AdminCardController {

    private final CardService cardService;

    @GetMapping("/account/{accountId}")
    public ResponseEntity<ApiResponse<List<CardDto>>> cardsOfAccount(@PathVariable Long accountId) {
        CallerIdentity.requireBankWork();
        return ResponseEntity.ok(ApiResponse.ok(cardService.getCardsOfAccountForStaff(accountId)));
    }
}
