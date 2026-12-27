package com.bankingsystem.user.service;

import java.time.Instant;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.user.device.ClientDevice;
import com.bankingsystem.user.entity.SignInAttempt;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.repository.SignInAttemptRepository;

import lombok.RequiredArgsConstructor;

/**
 * Every attempt to sign in, kept so the customer can see one that was not them. A failed attempt
 * keeps the device and the address, because that is the attempt worth looking at.
 */
@Service
@RequiredArgsConstructor
public class SignInHistory {

    private final SignInAttemptRepository signInAttemptRepository;

    @Transactional
    public void record(String username, User user, boolean succeeded, String failureCode, ClientDevice device) {
        signInAttemptRepository.save(SignInAttempt.builder()
                .userId(user == null ? null : user.getId())
                .username(username)
                .succeeded(succeeded)
                .failureCode(failureCode)
                .deviceLabel(device == null ? null : device.label())
                .ipAddress(device == null ? null : device.ipAddress())
                .attemptedAt(Instant.now())
                .build());
    }

    @Transactional(readOnly = true)
    public Page<SignInAttempt> forCustomer(Long userId, int page, int size) {
        return signInAttemptRepository.findByUserIdOrderByAttemptedAtDesc(
                userId, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
    }
}
