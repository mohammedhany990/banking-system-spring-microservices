package com.bankingsystem.user.admin;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.user.dto.AdminUserDto;
import com.bankingsystem.user.dto.RecordAuditRequest;
import com.bankingsystem.user.dto.RoleChangeRequest;
import com.bankingsystem.user.dto.UserStatusRequest;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.exception.ForbiddenOperationException;
import com.bankingsystem.user.repository.UserRepository;
import com.bankingsystem.user.service.AuditService;
import com.bankingsystem.user.service.RefreshTokenService;
import com.bankingsystem.user.service.SessionService;

import lombok.RequiredArgsConstructor;

/**
 * What an administrator may do to a person's account: find them, change their role, suspend or
 * reactivate them. Every change is recorded with the admin who made it and the reason given, and
 * suspending someone ends their open sessions so they are out of the app, not just refused at the
 * next sign-in.
 */
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserRepository userRepository;
    private final SessionService sessionService;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public Page<AdminUserDto> search(String search, int page, int size) {
        String term = "%" + (search == null || search.isBlank() ? "" : search.trim().toLowerCase()) + "%";
        return userRepository.search(term, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)))
                .map(this::toDto);
    }

    @Transactional
    public AdminUserDto changeRole(AuthenticatedCaller actor, Long userId, RoleChangeRequest request) {
        User user = findOrFail(userId);
        if (user.getId().equals(actor.userId())) {
            throw new ForbiddenOperationException("You cannot change your own role");
        }
        if (user.getRole() == request.getRole()) {
            return toDto(user);
        }
        user.setRole(request.getRole());
        User saved = userRepository.save(user);
        auditService.recordAdminAction(actor, "ROLE_CHANGED",
                "Role of " + saved.getUsername() + " changed to " + saved.getRole(),
                request.getReason(), saved.getCustomerId(), saved.getId());
        return toDto(saved);
    }

    @Transactional
    public AdminUserDto setActive(AuthenticatedCaller actor, Long userId, UserStatusRequest request) {
        User user = findOrFail(userId);
        if (user.getId().equals(actor.userId())) {
            throw new ForbiddenOperationException("You cannot suspend your own account");
        }
        user.setActive(Boolean.TRUE.equals(request.getActive()));
        User saved = userRepository.save(user);
        if (!saved.isActive()) {
            sessionService.endAll(saved.getId());
            refreshTokenService.revokeAll(saved);
        }
        auditService.recordAdminAction(actor,
                saved.isActive() ? "USER_REACTIVATED" : "USER_SUSPENDED",
                saved.getUsername() + (saved.isActive() ? " reactivated" : " suspended and signed out"),
                request.getReason(), saved.getCustomerId(), saved.getId());
        return toDto(saved);
    }

    @Transactional
    public AdminUserDto setActiveByCustomer(AuthenticatedCaller actor, Long customerId, UserStatusRequest request) {
        User user = userRepository.findByCustomerId(customerId)
                .orElseThrow(() -> new ForbiddenOperationException("No sign-in account for that customer"));
        return setActive(actor, user.getId(), request);
    }

    @Transactional
    public void recordAction(AuthenticatedCaller actor, RecordAuditRequest request) {
        auditService.recordAdminAction(actor, request.getEventType(), request.getDetails(),
                request.getReason(), request.getSubjectCustomerId(), request.getSubjectUserId());
    }

    private User findOrFail(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ForbiddenOperationException("No such user"));
    }

    private AdminUserDto toDto(User user) {
        return AdminUserDto.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .username(user.getUsername())
                .email(user.getEmail())
                .role(user.getRole())
                .customerId(user.getCustomerId())
                .active(user.isActive())
                .totpEnabled(user.isTotpEnabled())
                .build();
    }
}
