package com.bankingsystem.customer.controller;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.customer.dto.AddReplyRequest;
import com.bankingsystem.customer.dto.CreateTicketRequest;
import com.bankingsystem.customer.dto.SupportTicketDto;
import com.bankingsystem.customer.dto.TicketDetailDto;
import com.bankingsystem.customer.service.SupportTicketService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/tickets")
@RequiredArgsConstructor
public class SupportTicketController {

    private final SupportTicketService supportTicketService;

    @PostMapping
    public ResponseEntity<ApiResponse<SupportTicketDto>> open(@Valid @RequestBody CreateTicketRequest request,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(supportTicketService.open(request, acceptLanguage)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<SupportTicketDto>>> mine() {
        return ResponseEntity.ok(ApiResponse.ok(supportTicketService.mine()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<TicketDetailDto>> detail(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(supportTicketService.detail(id)));
    }

    @PostMapping("/{id}/replies")
    public ResponseEntity<ApiResponse<TicketDetailDto>> reply(@PathVariable Long id,
            @Valid @RequestBody AddReplyRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(supportTicketService.addCustomerReply(id, request)));
    }

    @PostMapping("/{id}/bank-replies")
    public ResponseEntity<ApiResponse<TicketDetailDto>> bankReply(@PathVariable Long id,
            @Valid @RequestBody AddReplyRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(supportTicketService.addBankReply(id, request)));
    }

    @PutMapping("/{id}/resolve")
    public ResponseEntity<ApiResponse<SupportTicketDto>> resolve(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(supportTicketService.resolve(id)));
    }

    @PutMapping("/{id}/close")
    public ResponseEntity<ApiResponse<SupportTicketDto>> close(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(supportTicketService.close(id)));
    }
}
