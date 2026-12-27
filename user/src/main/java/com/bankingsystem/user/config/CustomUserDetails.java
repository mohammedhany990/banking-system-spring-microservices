package com.bankingsystem.user.config;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.bankingsystem.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

/**
 * Sign-in is by email. That is the identifier a customer is given and the only one the sign-in
 * screen asks for, so there is no username to forget.
 *
 * The token this service issues carries the account's own username inside it; the filter uses
 * {@link #loadByUsername} to find the account again from that claim. That is not a sign-in option:
 * nothing in the product tells anyone they can sign in with a username.
 */
@Service
@RequiredArgsConstructor
public class CustomUserDetails implements UserDetailsService {

    private final UserRepository userRepository;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UsernameNotFoundException("No account uses that email"));
    }

    public UserDetails loadByUsername(String username) throws UsernameNotFoundException {
        return userRepository.findByUsername(username)
                .or(() -> userRepository.findByEmailIgnoreCase(username))
                .orElseThrow(() -> new UsernameNotFoundException("No account with that username: " + username));
    }
}
