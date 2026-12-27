package com.bankingsystem.user.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.bankingsystem.user.entity.RefreshToken;
import com.bankingsystem.user.entity.User;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("update RefreshToken t set t.revoked = true where t.user = :user and t.revoked = false")
    int revokeAllForUser(@Param("user") User user);

    @Modifying
    @Query("update RefreshToken t set t.revoked = true where t.user.id = :userId and t.revoked = false")
    int revokeAllForUserId(@Param("userId") Long userId);

    /** The whole family of tokens issued during one sign-in. */
    @Modifying
    @Query("update RefreshToken t set t.revoked = true where t.session.id = :sessionId and t.revoked = false")
    int revokeAllInSession(@Param("sessionId") Long sessionId);

    @Modifying
    @Query("update RefreshToken t set t.revoked = true where t.user.id = :userId and t.revoked = false and (t.session.id is null or t.session.id <> :keepSessionId)")
    int revokeAllForUserIdExceptSession(@Param("userId") Long userId, @Param("keepSessionId") Long keepSessionId);
}
