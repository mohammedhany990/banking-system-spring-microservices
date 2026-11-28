package com.bankingsystem.user.service;

import com.bankingsystem.user.dto.ChangePasswordRequest;
import com.bankingsystem.user.dto.LoginRequest;
import com.bankingsystem.user.dto.LoginResponse;
import com.bankingsystem.user.dto.RegisterRequest;
import com.bankingsystem.user.dto.TotpSetupResponse;
import com.bankingsystem.user.dto.UserResponse;
import com.bankingsystem.user.entity.User;

public interface UserService {

    UserResponse register(RegisterRequest request);

    LoginResponse login(LoginRequest request);

    LoginResponse refresh(String rawRefreshToken);

    void logout(String rawRefreshToken);

    UserResponse getProfile(User user);

    TotpSetupResponse setupTotp(User user);

    void enableTotp(User user, String code);

    void disableTotp(User user, String code);

    void changePassword(User user, ChangePasswordRequest request);
}
