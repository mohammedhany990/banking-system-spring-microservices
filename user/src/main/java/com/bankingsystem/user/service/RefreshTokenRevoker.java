package com.bankingsystem.user.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.user.repository.RefreshTokenRepository;

import lombok.RequiredArgsConstructor;

/**
 * Revocation that has to survive the exception that triggered it. Reuse detection throws, and
 * a throw rolls its own transaction back, so the revocation runs in a transaction of its own
 * and commits before the caller unwinds.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenRevoker {

    private final RefreshTokenRepository refreshTokenRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeEverySessionOf(Long userId) {
        refreshTokenRepository.revokeAllForUserId(userId);
    }
}
