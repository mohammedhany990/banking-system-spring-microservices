package com.bankingsystem.account.controller;

import java.util.List;

import com.bankingsystem.account.service.AccountService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.bankingsystem.account.dto.AccountDto;
import com.bankingsystem.account.dto.AccountResolutionDto;
import com.bankingsystem.account.dto.AccountOpeningRequest;
import com.bankingsystem.account.service.AccountApplicationService;
import com.bankingsystem.account.dto.AmountRequest;
import com.bankingsystem.account.helper.InternalCallAuthorizer;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.InternalCall;
import com.bankingsystem.security.InternalCallToken;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/accounts")
@RequiredArgsConstructor
public class AccountController {
    private final InternalCallToken internalCallToken;
    private final AccountService bankAccountService;
    private final AccountApplicationService accountApplicationService;
    private final InternalCallAuthorizer internalCallAuthorizer;

    @PostMapping
    public ResponseEntity<ApiResponse<AccountDto>> openFromApprovedApplication(
            @Valid @RequestBody AccountOpeningRequest request) {
        AccountDto createdAccount = accountApplicationService.openFromApprovedApplication(request.getApplicationId());
        ApiResponse<AccountDto> response = ApiResponse.<AccountDto>builder()
                .success(true)
                .message("Bank account opened from an approved application")
                .data(createdAccount)
                .build();
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<AccountDto>>> getAllAccounts() {
        List<AccountDto> accounts = bankAccountService.getAllAccounts();
        ApiResponse<List<AccountDto>> response = ApiResponse.<List<AccountDto>>builder()
                .success(true)
                .message("List of bank accounts")
                .data(accounts)
                .build();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AccountDto>> getAccountById(@PathVariable Long id) {
        AccountDto account = bankAccountService.getAccountById(id);
        ApiResponse<AccountDto> response = ApiResponse.<AccountDto>builder()
                .success(true)
                .message("Bank account retrieved successfully")
                .data(account)
                .build();
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteAccount(@PathVariable Long id) {
        bankAccountService.deleteAccount(id);
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .success(true)
                .message("Bank account deleted successfully")
                .data(null)
                .build();
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<AccountDto>> updateAccount(@PathVariable Long id,
            @Valid @RequestBody AccountDto bankAccountDto) {
        AccountDto updatedAccount = bankAccountService.updateAccount(id, bankAccountDto);
        ApiResponse<AccountDto> response = ApiResponse.<AccountDto>builder()
                .success(true)
                .message("Bank account updated successfully")
                .data(updatedAccount)
                .build();
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}/activate")
    public ResponseEntity<ApiResponse<AccountDto>> activateAccount(@PathVariable Long id) {
        AccountDto activatedAccount = bankAccountService.activateAccount(id);
        ApiResponse<AccountDto> response = ApiResponse.<AccountDto>builder()
                .success(true)
                .message("Bank account activated successfully")
                .data(activatedAccount)
                .build();
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<ApiResponse<AccountDto>> deactivateAccount(@PathVariable Long id) {

        AccountDto deactivatedAccount = bankAccountService.deactivateAccount(id);

        ApiResponse<AccountDto> response = ApiResponse.<AccountDto>builder()
                .success(true)
                .message("Bank account deactivated successfully")
                .data(deactivatedAccount)
                .build();
                
        return ResponseEntity.ok(response);
    }

    @GetMapping("/customer/{customerId}")
    public ResponseEntity<ApiResponse<List<AccountDto>>> getAccountsByCustomerId(@PathVariable Long customerId) {
        List<AccountDto> accounts = bankAccountService.getAccountsByCustomerId(customerId);
        ApiResponse<List<AccountDto>> response = ApiResponse.<List<AccountDto>>builder()
                .success(true)
                .message("List of bank accounts for customer")
                .data(accounts)
                .build();
        return ResponseEntity.ok(response);
    }

    /**
     * A signed-in payer checking a number before sending money. It answers with a masked name
     * and the last four digits, never the account itself, and it is rate limited per caller.
     */
    @GetMapping("/resolve/{accountNumber}")
    public ResponseEntity<ApiResponse<AccountResolutionDto>> resolveAccount(@PathVariable String accountNumber) {
        AccountResolutionDto resolved = bankAccountService.resolveAccount(accountNumber);
        return ResponseEntity.ok(ApiResponse.<AccountResolutionDto>builder()
                .success(true)
                .message("Account resolved")
                .data(resolved)
                .build());
    }

    /**
     * The same lookup for the bank's own services, which need the account to move money into it.
     * Only a caller holding the internal secret is let in, and the gateway strips that header
     * from anything arriving from outside.
     */
    @GetMapping("/internal/resolve/{accountNumber}")
    public ResponseEntity<ApiResponse<AccountDto>> resolveAccountForInternalUse(@PathVariable String accountNumber,
            @RequestHeader(value = InternalCall.HEADER, required = false) String internalToken) {
        internalCallAuthorizer.requireInternalCall(internalToken);
        AccountDto resolved = bankAccountService.resolveAccountForInternalUse(accountNumber);
        return ResponseEntity.ok(ApiResponse.<AccountDto>builder()
                .success(true)
                .message("Account resolved")
                .data(resolved)
                .build());
    }

    @GetMapping("/account-number/{accountNumber}")
    public ResponseEntity<ApiResponse<List<AccountDto>>> getAccountsByAccountNumber(
            @PathVariable String accountNumber) {
        List<AccountDto> accounts = bankAccountService.getAccountsByAccountNumber(accountNumber);
        ApiResponse<List<AccountDto>> response = ApiResponse.<List<AccountDto>>builder()
                .success(true)
                .message("List of bank accounts by account number")
                .data(accounts)
                .build();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/account-type/{accountType}")
    public ResponseEntity<ApiResponse<List<AccountDto>>> getAccountsByAccountType(
            @PathVariable String accountType) {

        List<AccountDto> accounts = bankAccountService.getAccountsByAccountType(accountType);
        ApiResponse<List<AccountDto>> response = ApiResponse.<List<AccountDto>>builder()
                .success(true)
                .message("List of bank accounts by account type")
                .data(accounts)
                .build();
        return ResponseEntity.ok(response);
    }

   
    @PostMapping("/{id}/debit")
    public ResponseEntity<ApiResponse<AccountDto>> debit(
            @PathVariable Long id,
            @Valid @RequestBody AmountRequest request) {
        AccountDto updatedAccount = bankAccountService.debit(id, request.getAmount());
        return ResponseEntity.ok(ApiResponse.<AccountDto>builder()
                .success(true)
                .message("Amount debited successfully")
                .data(updatedAccount)
                .build());
    }

    @PostMapping("/{id}/credit")
    public ResponseEntity<ApiResponse<AccountDto>> credit(
            @PathVariable Long id,
            @Valid @RequestBody AmountRequest request) {
        AccountDto updatedAccount = bankAccountService.credit(id, request.getAmount());
        return ResponseEntity.ok(ApiResponse.<AccountDto>builder()
                .success(true)
                .message("Amount credited successfully")
                .data(updatedAccount)
                .build());
    }

    /**
     * Whose account this is, for the bank's own work: the transaction service has to know who to
     * notify when money lands, and the customer-facing lookup deliberately does not say.
     */
    @GetMapping("/{id}/internal-owner")
    public ResponseEntity<ApiResponse<Long>> internalOwner(
            @PathVariable Long id,
            @RequestHeader(value = InternalCall.HEADER, required = false) String serviceToken) {
        if (!internalCallToken.matches(serviceToken)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.<Long>failed("FORBIDDEN", "Only the bank asks whose account this is"));
        }
        return ResponseEntity.ok(ApiResponse.<Long>builder()
                .success(true)
                .message("Account owner")
                .data(bankAccountService.customerOf(id))
                .build());
    }

    /**
     * The receiving side of a transfer. It is not open to a customer: the receiving account is
     * someone else's by design, so the credential checked here is the bank's own, the same one
     * every service uses for the work it does with no customer behind it.
     */
    @PostMapping("/{id}/internal-credit")
    public ResponseEntity<ApiResponse<AccountDto>> internalCredit(
            @PathVariable Long id,
            @Valid @RequestBody AmountRequest request,
            @RequestHeader(value = InternalCall.HEADER, required = false) String serviceToken) {
        if (!internalCallToken.matches(serviceToken)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.<AccountDto>failed("FORBIDDEN", "Only the bank can credit this account"));
        }
        AccountDto updatedAccount = bankAccountService.creditAsBank(id, request.getAmount());
        return ResponseEntity.ok(ApiResponse.<AccountDto>builder()
                .success(true)
                .message("Amount credited successfully")
                .data(updatedAccount)
                .build());
    }

}
