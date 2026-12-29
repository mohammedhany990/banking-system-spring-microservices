package com.bankingsystem.user.controller;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.user.config.SignedInSession;
import com.bankingsystem.user.dto.SessionDto;
import com.bankingsystem.user.dto.SignInAttemptDto;
import com.bankingsystem.user.entity.DeviceSession;
import com.bankingsystem.user.entity.SignInAttempt;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.service.AuditService;
import com.bankingsystem.user.service.SecurityNotice;
import com.bankingsystem.user.service.SessionService;
import com.bankingsystem.user.service.SignInHistory;

import lombok.RequiredArgsConstructor;

/**
 * What the customer can see and do about their own sign-ins: the devices that are open, the
 * attempts that were made, and the two ways to close them.
 */
@RestController
@RequestMapping("/api/v1/security")
@RequiredArgsConstructor
public class SecurityController {

    private final SessionService sessionService;
    private final SignInHistory signInHistory;
    private final SecurityNotice securityNotice;
    private final AuditService auditService;

    @GetMapping("/sessions")
    public ResponseEntity<ApiResponse<List<SessionDto>>> openSessions(@AuthenticationPrincipal User user) {
        Long current = SignedInSession.current();
        List<SessionDto> sessions = sessionService.openSessions(user.getId()).stream()
                .map(session -> toDto(session, current))
                .toList();
        return ResponseEntity.ok(ApiResponse.<List<SessionDto>>builder()
                .success(true)
                .message("Open devices")
                .data(sessions)
                .build());
    }

    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<ApiResponse<Void>> endSession(@AuthenticationPrincipal User user,
            @PathVariable Long sessionId) {
        DeviceSession ended = sessionService.end(user.getId(), sessionId);
        boolean wasCurrent = sessionId.equals(SignedInSession.current());
        auditService.record(user, "SESSION_ENDED", "Signed out " + ended.getLabel(), "signed_out_device", ended.getLabel());
        if (!wasCurrent) {
            securityNotice.sessionEnded(user, ended.getLabel());
        }
        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Device signed out")
                .build());
    }

    /**
     * The button behind "this was not me": every device except this one is signed out and the
     * customer is told about it. The current device stays so they can change the password.
     */
    @PostMapping("/sessions/end-others")
    public ResponseEntity<ApiResponse<Integer>> endOtherSessions(@AuthenticationPrincipal User user) {
        int ended = sessionService.endAllExcept(user.getId(), SignedInSession.current());
        auditService.record(user, "OTHER_SESSIONS_ENDED",
                ended + " other session(s) signed out by the customer", "other_sessions_signed_out",
                String.valueOf(ended));
        if (ended > 0) {
            securityNotice.otherSessionsEnded(user, ended);
        }
        return ResponseEntity.ok(ApiResponse.<Integer>builder()
                .success(true)
                .message("Other devices signed out")
                .data(ended)
                .build());
    }

    @GetMapping("/sign-in-attempts")
    public ResponseEntity<ApiResponse<Page<SignInAttemptDto>>> signInAttempts(@AuthenticationPrincipal User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<SignInAttemptDto> attempts = signInHistory.forCustomer(user.getId(), page, size)
                .map(this::toDto);
        return ResponseEntity.ok(ApiResponse.<Page<SignInAttemptDto>>builder()
                .success(true)
                .message("Sign-in history")
                .data(attempts)
                .build());
    }

    private SessionDto toDto(DeviceSession session, Long currentSessionId) {
        return SessionDto.builder()
                .id(session.getId())
                .label(session.getLabel())
                .location(locationOf(session.getClientTimeZone()))
                .clientTimeZone(session.getClientTimeZone())
                .ipAddress(session.getIpAddress())
                .firstSeen(session.getFirstSeen())
                .lastSeen(session.getLastSeen())
                .current(currentSessionId != null && currentSessionId.equals(session.getId()))
                .build();
    }

    private SignInAttemptDto toDto(SignInAttempt attempt) {
        return SignInAttemptDto.builder()
                .id(attempt.getId())
                .attemptedAt(attempt.getAttemptedAt())
                .deviceLabel(attempt.getDeviceLabel())
                .ipAddress(attempt.getIpAddress())
                .succeeded(attempt.isSucceeded())
                .failureCode(attempt.getFailureCode())
                .build();
    }

    private String locationOf(String timeZone) {
        if (timeZone == null || !timeZone.contains("/")) {
            return null;
        }
        String city = timeZone.substring(timeZone.lastIndexOf('/') + 1).replace('_', ' ');
        return city.isBlank() ? null : city;
    }
}
