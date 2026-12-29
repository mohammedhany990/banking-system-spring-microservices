package com.bankingsystem.customer.admin;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.customer.dto.AddReplyRequest;
import com.bankingsystem.customer.dto.SupportTicketDto;
import com.bankingsystem.customer.dto.TicketDetailDto;
import com.bankingsystem.customer.service.SupportTicketService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/admin/support-tickets")
@RequiredArgsConstructor
public class AdminSupportTicketController {

    private final SupportTicketService supportTicketService;

    @PostMapping("/{id}/replies")
    public ResponseEntity<ApiResponse<TicketDetailDto>> reply(@PathVariable Long id,
            @Valid @RequestBody AddReplyRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(supportTicketService.addBankReply(id, request)));
    }

    @PutMapping("/{id}/resolve")
    public ResponseEntity<ApiResponse<SupportTicketDto>> resolve(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(supportTicketService.resolve(id)));
    }
}
