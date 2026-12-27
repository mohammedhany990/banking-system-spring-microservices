package com.bankingsystem.user.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.user.device.ClientDevice;
import com.bankingsystem.user.entity.DeviceSession;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.exception.SessionNotFoundException;
import com.bankingsystem.user.repository.DeviceSessionRepository;
import com.bankingsystem.user.repository.RefreshTokenRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The customer's open devices. A session is opened when someone signs in, kept alive while they
 * use the app, and ended when they sign out, end it from another device, change their password
 * or reset it. Ending a session revokes every token issued inside it, so a device that was ended
 * cannot refresh its way back in.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SessionService {

    private final DeviceSessionRepository deviceSessionRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    /** True when this customer has never signed in from a device that looks like this one. */
    public boolean isNewDevice(Long userId, ClientDevice device) {
        return !deviceSessionRepository.existsByUserIdAndLabelAndClientTimeZone(
                userId, device.label(), device.timeZone());
    }

    @Transactional
    public DeviceSession open(User user, ClientDevice device) {
        Instant now = Instant.now();
        Optional<DeviceSession> alreadyOpen = deviceSessionRepository
                .findByUserIdAndEndedFalseOrderByLastSeenDesc(user.getId()).stream()
                .filter(session -> session.getLabel().equals(device.label()))
                .filter(session -> java.util.Objects.equals(session.getClientTimeZone(), device.timeZone()))
                .findFirst();
        if (alreadyOpen.isPresent()) {
            DeviceSession session = alreadyOpen.get();
            session.setLastSeen(now);
            session.setIpAddress(device.ipAddress());
            return deviceSessionRepository.save(session);
        }
        return deviceSessionRepository.save(DeviceSession.builder()
                .user(user)
                .label(device.label())
                .clientTimeZone(device.timeZone())
                .ipAddress(device.ipAddress())
                .firstSeen(now)
                .lastSeen(now)
                .ended(false)
                .build());
    }

    @Transactional
    public void touch(Long sessionId) {
        if (sessionId == null) {
            return;
        }
        deviceSessionRepository.findById(sessionId).ifPresent(session -> {
            session.setLastSeen(Instant.now());
            deviceSessionRepository.save(session);
        });
    }

    @Transactional(readOnly = true)
    public List<DeviceSession> openSessions(Long userId) {
        return deviceSessionRepository.findByUserIdAndEndedFalseOrderByLastSeenDesc(userId);
    }

    @Transactional
    public DeviceSession end(Long userId, Long sessionId) {
        DeviceSession session = deviceSessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(SessionNotFoundException::new);
        close(session);
        return session;
    }

    /** Ends every open session of this customer except the one named, and returns how many ended. */
    @Transactional
    public int endAllExcept(Long userId, Long keepSessionId) {
        int ended = 0;
        for (DeviceSession session : deviceSessionRepository.findByUserIdAndEndedFalseOrderByLastSeenDesc(userId)) {
            if (keepSessionId != null && keepSessionId.equals(session.getId())) {
                continue;
            }
            close(session);
            ended++;
        }
        return ended;
    }

    @Transactional
    public void endAll(Long userId) {
        endAllExcept(userId, null);
    }

    @Transactional(readOnly = true)
    public boolean isEnded(Long sessionId) {
        return sessionId != null && deviceSessionRepository.findById(sessionId)
                .map(DeviceSession::isEnded)
                .orElse(false);
    }

    private void close(DeviceSession session) {
        session.setEnded(true);
        session.setEndedAt(Instant.now());
        deviceSessionRepository.save(session);
        refreshTokenRepository.revokeAllInSession(session.getId());
        log.info("Ended session {} for user {}", session.getId(), session.getUser().getId());
    }
}
