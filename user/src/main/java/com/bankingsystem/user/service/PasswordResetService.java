package com.bankingsystem.user.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.exception.PasswordResetCodeException;
import com.bankingsystem.user.repository.UserRepository;

import lombok.Getter;

@Service
public class PasswordResetService {

    private static final Duration OTP_LIFETIME = Duration.ofMinutes(10);
    private static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final DefaultRedisScript<Long> CONSUME_OTP = script(
            "local stored = redis.call('GET', KEYS[1]) "
                    + "if not stored then return -1 end "
                    + "local maxAttempts = tonumber(ARGV[2]) "
                    + "local attempts = tonumber(redis.call('GET', KEYS[2]) or '0') "
                    + "if attempts >= maxAttempts then redis.call('DEL', KEYS[1], KEYS[2]); return -1 end "
                    + "if stored == ARGV[1] then redis.call('DEL', KEYS[1], KEYS[2]); return 1 end "
                    + "attempts = attempts + 1 "
                    + "if attempts >= maxAttempts then redis.call('DEL', KEYS[1], KEYS[2]); return -1 end "
                    + "redis.call('SET', KEYS[2], attempts, 'EX', tonumber(ARGV[3])) "
                    + "return 0");
    private static final DefaultRedisScript<Long> INVALIDATE_OTP = script(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then "
                    + "redis.call('DEL', KEYS[1], KEYS[2], KEYS[3]); return 1 "
                    + "end return 0");

    private final UserRepository userRepository;
    private final StringRedisTemplate redisTemplate;
    private final BCryptPasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final SessionService sessionService;
    private final SecurityNotice securityNotice;
    private final AuditService auditService;
    private final SecretKeySpec otpHashKey;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(
            UserRepository userRepository,
            StringRedisTemplate redisTemplate,
            BCryptPasswordEncoder passwordEncoder,
            RefreshTokenService refreshTokenService,
            SessionService sessionService,
            SecurityNotice securityNotice,
            AuditService auditService,
            @Value("${jwt.secret:}") String jwtSecret) {
        this.userRepository = userRepository;
        this.redisTemplate = redisTemplate;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
        this.sessionService = sessionService;
        this.securityNotice = securityNotice;
        this.auditService = auditService;
        this.otpHashKey = deriveOtpHashKey(jwtSecret);
    }

    @Transactional
    public Optional<PasswordResetEmailPayload> createResetCodeForEmail(String email) {
        User user = userRepository.findByEmailIgnoreCaseForUpdate(email.trim()).orElse(null);
        if (user == null) {
            return Optional.empty();
        }

        String resendKey = key(user.getId(), "resend");
        Boolean allowed = redisTemplate.opsForValue().setIfAbsent(resendKey, "1", RESEND_COOLDOWN);
        if (!Boolean.TRUE.equals(allowed)) {
            return Optional.empty();
        }

        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        String otpHash = hashOtp(user.getId(), code);
        String otpKey = key(user.getId(), "otp");
        String attemptsKey = key(user.getId(), "attempts");
        try {
            redisTemplate.opsForValue().set(otpKey, otpHash, OTP_LIFETIME);
            redisTemplate.opsForValue().set(attemptsKey, "0", OTP_LIFETIME);
        } catch (RuntimeException ex) {
            redisTemplate.delete(List.of(resendKey, otpKey, attemptsKey));
            throw ex;
        }
        return Optional.of(new PasswordResetEmailPayload(user.getId(), user.getCustomerId(), user.getEmail(), code,
                otpHash));
    }

    public void discardUnsentResetCode(Long userId, String otpHash) {
        redisTemplate.execute(INVALIDATE_OTP,
                List.of(key(userId, "otp"), key(userId, "attempts"), key(userId, "resend")), otpHash);
    }

    @Transactional
    public void resetPassword(String email, String code, String newPassword) {
        User user = userRepository.findByEmailIgnoreCaseForUpdate(email.trim()).orElse(null);
        if (user == null) {
            throw new PasswordResetCodeException();
        }

        String otpHash = hashOtp(user.getId(), code);
        Long consumed = redisTemplate.execute(CONSUME_OTP,
                List.of(key(user.getId(), "otp"), key(user.getId(), "attempts")),
                otpHash, String.valueOf(MAX_FAILED_ATTEMPTS), String.valueOf(OTP_LIFETIME.toSeconds()));
        if (!Long.valueOf(1L).equals(consumed)) {
            throw new PasswordResetCodeException();
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        refreshTokenService.revokeAll(user);
        sessionService.endAll(user.getId());
        securityNotice.passwordReset(user);
        auditService.record(user, "PASSWORD_RESET", "Password reset; refresh sessions revoked", "password_reset");
    }

    private String key(Long userId, String kind) {
        return "hany-bank:password-reset:{" + userId + "}:" + kind;
    }

    private String hashOtp(Long userId, String code) {
        if (otpHashKey == null) {
            throw new IllegalStateException("A JWT secret is required to protect password reset codes.");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(otpHashKey);
            return HexFormat.of().formatHex(mac.doFinal((userId + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Password reset code hashing is unavailable.", ex);
        }
    }

    private static SecretKeySpec deriveOtpHashKey(String jwtSecret) {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            return null;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] derived = mac.doFinal("hany-bank/password-reset-otp/v1".getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(derived, "HmacSHA256");
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Password reset code hashing is unavailable.", ex);
        }
    }

    private static DefaultRedisScript<Long> script(String text) {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText(text);
        script.setResultType(Long.class);
        return script;
    }

    @Getter
    public static class PasswordResetEmailPayload {
        private final Long userId;
        private final Long customerId;
        private final String email;
        private final String code;
        private final String otpHash;

        public PasswordResetEmailPayload(Long userId, Long customerId, String email, String code, String otpHash) {
            this.userId = userId;
            this.customerId = customerId;
            this.email = email;
            this.code = code;
            this.otpHash = otpHash;
        }
    }
}
