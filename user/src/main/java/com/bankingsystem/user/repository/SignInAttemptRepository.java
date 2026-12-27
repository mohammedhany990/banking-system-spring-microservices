package com.bankingsystem.user.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.bankingsystem.user.entity.SignInAttempt;

@Repository
public interface SignInAttemptRepository extends JpaRepository<SignInAttempt, Long> {

    Page<SignInAttempt> findByUserIdOrderByAttemptedAtDesc(Long userId, Pageable pageable);
}
