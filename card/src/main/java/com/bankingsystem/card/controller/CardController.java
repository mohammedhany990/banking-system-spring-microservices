package com.bankingsystem.card.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.card.dto.AuthorisationRequest;
import com.bankingsystem.card.dto.CardAuthorisationDto;
import com.bankingsystem.card.dto.CardDto;
import com.bankingsystem.card.dto.CardLimitsRequest;
import com.bankingsystem.card.dto.CreateCardRequest;
import com.bankingsystem.card.dto.InternationalUseRequest;
import com.bankingsystem.card.dto.PinChangeRequest;
import com.bankingsystem.card.service.CardService;
import com.bankingsystem.contract.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/cards")
@RequiredArgsConstructor
public class CardController {

    private final CardService cardService;

    @PostMapping
    public ResponseEntity<ApiResponse<CardDto>> createCard(@Valid @RequestBody CreateCardRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(cardService.createCard(request)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<CardDto>> getCardById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(cardService.getCardById(id)));
    }

    @GetMapping("/account/{accountId}")
    public ResponseEntity<ApiResponse<List<CardDto>>> getCardsByAccountId(@PathVariable Long accountId) {
        return ResponseEntity.ok(ApiResponse.ok(cardService.getCardsByAccountId(accountId)));
    }

    @PutMapping("/{id}/freeze")
    public ResponseEntity<ApiResponse<CardDto>> freezeCard(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(cardService.freezeCard(id)));
    }

    @PutMapping("/{id}/unfreeze")
    public ResponseEntity<ApiResponse<CardDto>> unfreezeCard(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(cardService.unfreezeCard(id)));
    }

    @PutMapping("/{id}/block")
    public ResponseEntity<ApiResponse<CardDto>> blockCard(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(cardService.blockCard(id)));
    }

    @PutMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<CardDto>> cancelCard(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(cardService.cancelCard(id)));
    }

    @PutMapping("/{id}/replace")
    public ResponseEntity<ApiResponse<CardDto>> replaceCard(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(cardService.replaceCard(id)));
    }

    @PutMapping("/{id}/international")
    public ResponseEntity<ApiResponse<CardDto>> setInternationalUse(@PathVariable Long id,
            @RequestBody InternationalUseRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(cardService.setInternationalUse(id, request.isEnabled())));
    }

    @PutMapping("/{id}/limits")
    public ResponseEntity<ApiResponse<CardDto>> setLimits(@PathVariable Long id,
            @Valid @RequestBody CardLimitsRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(cardService.setLimits(id, request)));
    }

    @PutMapping("/{id}/pin")
    public ResponseEntity<ApiResponse<CardDto>> changePin(@PathVariable Long id,
            @Valid @RequestBody PinChangeRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(cardService.changePin(id, request)));
    }

    @GetMapping("/{id}/authorisations")
    public ResponseEntity<ApiResponse<List<CardAuthorisationDto>>> authorisations(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(cardService.authorisations(id)));
    }

    @PostMapping("/{id}/authorisations")
    public ResponseEntity<ApiResponse<CardAuthorisationDto>> authorise(@PathVariable Long id,
            @Valid @RequestBody AuthorisationRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(cardService.authorise(id, request)));
    }
}
