package com.bankingsystem.user.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.user.entity.DeviceSession;
import com.bankingsystem.user.entity.RefreshToken;
import com.bankingsystem.user.exception.InvalidRefreshTokenException;
import com.bankingsystem.user.exception.RefreshTokenReuseException;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.repository.RefreshTokenRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final long REFRESH_TOKEN_DAYS = 30;

    private final RefreshTokenRepository refreshTokenRepository;
    private final RefreshTokenRevoker refreshTokenRevoker;
    private final SessionService sessionService;
    private final SecureRandom random = new SecureRandom();

    public record IssuedToken(String rawToken, RefreshToken entity) {
    }

    @Transactional
    public IssuedToken issue(User user, DeviceSession session) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = HexFormat.of().formatHex(bytes);
        RefreshToken entity = RefreshToken.builder()
                .user(user)
                .session(session)
                .tokenHash(hash(raw))
                .expiresAt(Instant.now().plus(REFRESH_TOKEN_DAYS, ChronoUnit.DAYS))
                .revoked(false)
                .build();
        return new IssuedToken(raw, refreshTokenRepository.save(entity));
    }

    @Transactional
    public IssuedToken rotate(String rawToken) {
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash(rawToken))
                .orElseThrow(InvalidRefreshTokenException::new);

        if (existing.isRevoked()) {
            // A token that was already rotated came back. End every session on this account,
            // in its own transaction so the revocation survives the throw below.
            refreshTokenRevoker.revokeEverySessionOf(existing.getUser().getId());
            throw new RefreshTokenReuseException();
        }
        if (existing.getExpiresAt().isBefore(Instant.now())) {
            throw new InvalidRefreshTokenException();
        }
        DeviceSession session = existing.getSession();
        if (session != null && session.isEnded()) {
            // The device was signed out, so its tokens are dead even if this one still looks valid.
            throw new InvalidRefreshTokenException();
        }

        IssuedToken next = issue(existing.getUser(), session);
        existing.setRevoked(true);
        existing.setReplacedById(next.entity().getId());
        refreshTokenRepository.save(existing);
        if (session != null) {
            sessionService.touch(session.getId());
        }
        return next;
    }

    /** Signing out ends the session the token belongs to, which kills the whole family. */
    @Transactional
    public DeviceSession endSessionOf(String rawToken) {
        RefreshToken token = refreshTokenRepository.findByTokenHash(hash(rawToken))
                .orElseThrow(InvalidRefreshTokenException::new);
        if (token.getSession() == null) {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
            return null;
        }
        return sessionService.end(token.getUser().getId(), token.getSession().getId());
    }

    @Transactional
    public void revoke(String rawToken) {
        refreshTokenRepository.findByTokenHash(hash(rawToken)).ifPresent(token -> {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
        });
    }

    @Transactional
    public void revokeAll(User user) {
        refreshTokenRepository.revokeAllForUser(user);
    }

    static String hash(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
