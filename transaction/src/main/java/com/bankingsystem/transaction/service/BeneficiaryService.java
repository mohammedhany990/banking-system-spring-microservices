package com.bankingsystem.transaction.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.transaction.client.AccountClient;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.entity.Beneficiary;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.helper.CallerIdentity;
import com.bankingsystem.transaction.repository.BeneficiaryRepository;

import feign.FeignException;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BeneficiaryService {

    private final BeneficiaryRepository beneficiaryRepository;
    private final AccountClient accountClient;

    @Transactional
    public Beneficiary add(String accountNumber, String nickname) {
        Long customerId = CallerIdentity.requireCustomerId();
        if (accountNumber == null || accountNumber.isBlank() || nickname == null || nickname.isBlank()) {
            throw new InvalidTransactionException("Account number and nickname are required");
        }
        ApiResponse<AccountDto> resolved;
        try {
            resolved = accountClient.resolveDirectory(accountNumber.trim());
        } catch (FeignException.NotFound e) {
            throw new InvalidTransactionException("No account matches that number");
        }
        if (resolved == null || !resolved.isSuccess() || resolved.getData() == null) {
            throw new InvalidTransactionException("Could not verify that account number right now");
        }
        if (!resolved.getData().isActive()) {
            throw new InvalidTransactionException("That account is not active");
        }
        return beneficiaryRepository.save(Beneficiary.builder()
                .customerId(customerId)
                .accountId(resolved.getData().getId())
                .accountNumber(accountNumber.trim())
                .nickname(nickname.trim())
                .createdAt(LocalDateTime.now())
                .build());
    }

    public List<Beneficiary> list() {
        return beneficiaryRepository.findByCustomerId(CallerIdentity.requireCustomerId());
    }

    @Transactional
    public void remove(Long id) {
        Beneficiary beneficiary = beneficiaryRepository.findById(id)
                .orElseThrow(() -> new InvalidTransactionException("Beneficiary not found"));
        CallerIdentity.requireOwnership(beneficiary.getCustomerId());
        beneficiaryRepository.delete(beneficiary);
    }
}
